package com.wcc.server.service;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.entity.*;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.repository.*;
import com.wcc.server.service.impl.ResumeContentServiceImpl;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
class ResumeContentServiceTest {
    static class Query<T> extends LambdaQueryChainWrapper<T> {
        final Supplier<List<T>> source;
        Query(Class<T> type,Supplier<List<T>> source){super(type);this.source=source;}
        @Override public List<T> list(){return source.get();}
        @Override public T one(){return source.get().stream().findFirst().orElse(null);}
    }
    final Resume resume=Resume.builder().id(10L).userId(20L).isDeleted((byte)0).build();
    final List<ResumeContent> records=new ArrayList<>();
    long next=100;
    @SuppressWarnings("unchecked")
    <T>T repository(Class<T> type,boolean content){
        return (T)Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(proxy,method,args)->switch(method.getName()){
            case "lambdaQuery" -> content?new Query<>(ResumeContent.class,()->records.stream().filter(x->x.getIsDeleted()==0).toList()):new Query<>(Resume.class,()->List.of(resume));
            case "getById" -> records.stream().filter(x->Objects.equals(x.getId(),args[0])).findFirst().orElse(null);
            case "save" -> {ResumeContent row=(ResumeContent)args[0];row.setId(next++);records.add(row);yield true;}
            case "updateById" -> true;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }
    ResumeContentService service(){return new ResumeContentServiceImpl(new ResumeReadService(null,null) {
        @Override public void writable(Long id,Long uid) {}
        @Override public boolean busy(Long id,Long uid) {return false;}
    },repository(ResumeRepository.class,false),repository(ResumeContentRepository.class,true),null);}
    ResumeContent row(long id,ModuleTypeEnum type,int order,Map<String,Object> data){var c=ResumeContent.builder().id(id).resumeId(10L).moduleType(type).sortOrder(order).moduleData(new HashMap<>(data)).build();records.add(c);return c;}
    private final com.fasterxml.jackson.databind.ObjectMapper mapper=new com.fasterxml.jackson.databind.ObjectMapper();
    private ResumePatch.Section section(String id,String type,String fields,ResumePatch.Entry... entries) throws Exception {
        return new ResumePatch.Section(id,type,(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree(fields),
            Set.of("WORK","EDU","SKILL","PROJECT").contains(type)?List.of(entries):null);
    }
    private ResumePatch.Entry item(Integer source,String fields) throws Exception {
        return new ResumePatch.Entry(source,(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree(fields));
    }

    @Test void visibleSectionsOmitNullFieldsButKeepExplicitEmptyValues() throws Exception {
        var doc=mapper.readTree("""
            {"content":[
              {"id":"81","moduleType":1,"moduleData":{"intent":null}},
              {"id":"82","moduleType":4,"moduleData":{"items":null}},
              {"id":"83","moduleType":4,"moduleData":{"items":[
                {"name":"","skills":null,"highlights":null,"current":false},
                {"highlights":[]}]}}
            ]}
            """);
        var rows=mapper.valueToTree(ResumeReadService.visibleSections(doc));
        assertEquals(mapper.createObjectNode(),rows.at("/0/data"));
        assertEquals(mapper.createObjectNode(),rows.at("/1/data"));
        assertEquals(mapper.readTree("""
            [{"name":"","current":false},{"highlights":[]}]
            """),rows.at("/2/data/items"));
    }

    @Test void suggestionSectionsMaskPrivateFieldsAndPreserveFalse() throws Exception {
        var doc=mapper.readTree("""
            {"content":[{"id":"81","moduleType":4,"moduleData":{"items":[
               {"name":"demo","current":false,"role":"a@example.net","private":"secret"}]}},
               {"id":"82","moduleType":1,"moduleData":{"headerHidden":true}}]}
            """);
        var rows=ResumeReadService.visibleSections(doc);
        assertEquals(1,rows.size());
        var item=mapper.valueToTree(rows.get(0)).at("/data/items/0");
        assertTrue(item.path("current").isBoolean());
        assertFalse(item.path("current").asBoolean());
        assertEquals("[已隐藏]",item.path("role").asText());
        assertFalse(item.has("private"));
    }

    @Test void pythonWireFormatSupportsSubsequentEdits() throws Exception {
        var doc=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree("""
            {"content":[{"id":"81","moduleType":4,"moduleData":{"items":[{"name":"项目"},{"name":"B"}]}},
             {"id":"82","moduleType":8,"moduleData":{"content":"旧"}}]}
            """);
        var wire="""
            {
              "sections": [
                {
                  "id": "81",
                  "type": "PROJECT",
                  "fields": {},
                  "entries": [
                    {
                      "source": 2,
                      "fields": {
                        "description": "<p><strong>负责</strong></p>\\n<ol>\\n<li>A</li>\\n<li>B</li>\\n<li>C</li>\\n</ol>",
                        "highlights": [
                          "List<T>"
                        ]
                      }
                    }
                  ]
                },
                {
                  "id": null,
                  "type": "CUSTOM",
                  "fields": {
                    "title": "优势",
                    "content": "<p>测试</p>"
                  }
                }
              ],
              "deleted": [
                "82"
              ]
            }
            """;
        mapper.readValue(wire,ResumePatch.class).apply(doc);
        var project=doc.at("/content/0/moduleData/items/0");
        assertEquals("B",project.path("name").asText());
        assertTrue(project.path("description").asText().contains("<ol>"));
        assertEquals("List<T>",project.at("/highlights/0").asText());
        String id=doc.at("/content/1/id").asText();
        new ResumePatch(List.of(section(id,"CUSTOM","{\"content\":\"<p>继续修改</p>\"}"),
                section("81","PROJECT","{}",item(1,"{}"))),List.of()).apply(doc);
        assertEquals("<p>继续修改</p>",doc.at("/content/0/moduleData/content").asText());
        assertEquals("81",doc.at("/content/1/id").asText());
    }

    @Test void mixedOperationsPreserveUnsubmittedFieldsAndReserveId() throws Exception {
        var doc=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree("""
            {"content":[{"id":"81","moduleType":4,"moduleData":{"items":[{"name":"A"},{"name":"B"},{"name":"C","url":"private"}]}},
             {"id":"82","moduleType":8,"moduleData":{}}]}
            """);
        var project=section("81","PROJECT","{}",item(3,"{\"highlights\":[\"1. 结果\"]}"),item(1,"{}"),item(null,"{\"name\":\"D\"}"));
        new ResumePatch(List.of(section(null,"CUSTOM","{\"title\":\"优点\"}"),project),List.of("82")).apply(doc);
        assertTrue(doc.at("/content/0/id").asLong()<0);
        assertEquals(2,doc.path("content").size());
        var items=doc.at("/content/1/moduleData/items");
        assertEquals("private",items.at("/0/url").asText());
        assertEquals("1. 结果",items.at("/0/highlights/0").asText());
        assertEquals("A",items.at("/1/name").asText());
        assertEquals("D",items.at("/2/name").asText());
    }

    @Test void rejectsUnknownFieldsForeignIdsAndUnsafeHtml() throws Exception {
        var doc=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree("""
              {"content":[{"id":"81","moduleType":4,"moduleData":{"items":[{}]}}]}
              """);
        for(String body:List.of("{\"presentation\":\"x\"}","{\"description\":\"<img src=x>\"}","{\"highlights\":1}"))
            assertThrows(ResumePatch.Correction.class,()->new ResumePatch(List.of(section("81","PROJECT","{}",item(1,body))),List.of()).apply(doc.deepCopy()));
        assertThrows(BaseException.class,()->new ResumePatch(List.of(section("82","WORK","{}")),List.of("81")).apply(doc));
    }

    @Test void privacyPreservesMaskedContentAndRejectsRemoval() {
        String old="<p onclick='x'>联系 me@example.com</p>";
        assertEquals("<p>联系 [已隐藏]</p>",ResumePrivacy.mask(old,true,new ArrayList<>()));
        assertEquals("<p>联系邮箱 me@example.com</p>",ResumePrivacy.restore(old,"<p>联系邮箱 [已隐藏]</p>",true));
        assertThrows(ResumePatch.Correction.class,()->ResumePrivacy.restore(old,"联系",true));
    }

    @Test void nativeDeletionPersistsAfterRefreshAndCanBeRecreated(){
        var service=service();
        service.initialize(10L,20L);
        var work=records.stream().filter(r->r.getModuleType()==ModuleTypeEnum.WORK).findFirst().orElseThrow();
        service.deleteModule(10L,20L,work.getId());
        service.initialize(10L,20L);
        assertEquals(5,records.stream().filter(x->x.getIsDeleted()==0).count());
        service.createModule(10L,20L,2,Map.of());
        assertThrows(BaseException.class,()->service.createModule(10L,20L,2,Map.of()));
    }

    @Test void hiddenHeaderPreservesPresentation() throws Exception {
        var doc=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree("""
            {"content":[{"id":"11","moduleType":1,"moduleData":{"presentation":{"fontSize":14}}}]}
            """);
        new ResumePatch(List.of(),List.of("11")).apply(doc);
        assertTrue(doc.at("/content/0/moduleData/headerHidden").asBoolean());
        new ResumePatch(List.of(section(null,"BASIC","{}")),List.of()).apply(doc);
        assertEquals(14,doc.at("/content/0/moduleData/presentation/fontSize").asInt());
        assertFalse(doc.at("/content/0/moduleData/headerHidden").asBoolean());
    }

    @Test void independentChangesPreserveOtherModulesAndPrivateHeaderFields() throws Exception {
        var basic=row(5,ModuleTypeEnum.BASIC,0,Map.of("name","私人姓名","presentation",Map.of("fontSize",13)));
        var work=row(6,ModuleTypeEnum.WORK,10,Map.of("items",List.of(Map.of("company","原公司"))));
        var honors=row(7,ModuleTypeEnum.HONORS,20,Map.of("content","原文"));
        var reads=new ResumeReadService(null,repository(ResumeContentRepository.class,true));
        var suggestions=new ResumeSuggestions(null,reads,null,service());
        var before=reads.document(10L);
        var edited=before.deepCopy();
        new ResumePatch(List.of(section("5","BASIC","{\"city\":\"广州\"}"),
                section("7","HONORS","{\"content\":\"建议\"}"),
                section("6","WORK","{}",item(1,"{}")),
                section(null,"PROJECT","{}",item(null,"{\"name\":\"新项目\"}"))),List.of()).apply(edited);
        var changes=ResumeChange.diff(before,edited);
        assertEquals(List.of("UPDATE","UPDATE","ADD","REORDER"),changes.stream().map(ResumeChange::operation).toList());
        assertFalse(changes.get(0).payload().toString().contains("私人姓名"));
        honors.setModuleData(Map.of("content","用户手改"));
        basic.getModuleData().put("name","新姓名");
        for (var change:changes) {
            var card=change.payload().deepCopy().put("operation",change.operation()).put("contentId",change.contentId())
                    .put("moduleType",change.moduleType());
            suggestions.applyCard(20L,10L,card);
        }
        assertEquals("新姓名",basic.getModuleData().get("name"));
        assertEquals("建议",honors.getModuleData().get("content"));
        assertTrue(work.getSortOrder()>honors.getSortOrder());
        assertEquals(List.of(Map.of("name","新项目")),records.get(3).getModuleData().get("items"));
        assertEquals("原公司", mapper.valueToTree(work.getModuleData()).at("/items/0/company").asText());
    }

    @Test void headerSuggestionsChangeOnlyTheRequestedFields() throws Exception {
        var basic=row(5,ModuleTypeEnum.BASIC,0,Map.of("intent",Map.of("city","广州"),"name","姓名"));
        var reads=new ResumeReadService(null,repository(ResumeContentRepository.class,true));
        var suggestions=new ResumeSuggestions(null,reads,null,service());
        var visible=reads.document(10L);
        var hidden=visible.deepCopy();
        new ResumePatch(List.of(),List.of("5")).apply(hidden);
        var hide=ResumeChange.diff(visible,hidden).get(0);
        assertEquals(mapper.readTree("{\"headerHidden\":true}"),hide.payload().path("moduleData"));
        var show=ResumeChange.diff(hidden,visible).get(0);
        assertEquals(mapper.readTree("{\"headerHidden\":false}"),show.payload().path("moduleData"));
        basic.getModuleData().put("intent",Map.of("city","南京"));
        suggestions.applyCard(20L,10L,hide.payload().put("operation","UPDATE").put("contentId","5").put("moduleType",1));
        assertEquals(true,basic.getModuleData().get("headerHidden"));
        assertEquals(Map.of("city","南京"),basic.getModuleData().get("intent"));
        assertEquals("姓名",basic.getModuleData().get("name"));
    }

    @Test void deleteAndReorderUseIdsEvenForIdenticallyNamedModules() throws Exception {
        var first=row(4,ModuleTypeEnum.CUSTOM,10,Map.of("title","经历"));
        var second=row(5,ModuleTypeEnum.CUSTOM,20,Map.of("title","经历"));
        var last=row(6,ModuleTypeEnum.WORK,30,Map.of());
        var reads=new ResumeReadService(null,repository(ResumeContentRepository.class,true));
        var service=new ResumeSuggestions(null,reads,null,service());
        var before=reads.document(10L);
        var after=before.deepCopy();
        new ResumePatch(List.of(section("6","WORK","{}"),section("4","CUSTOM","{}")),List.of("5")).apply(after);
        var changes=ResumeChange.diff(before,after);
        assertEquals(List.of("DELETE","REORDER"),changes.stream().map(ResumeChange::operation).toList());
        var order=changes.get(1).payload().put("operation","REORDER");
        assertEquals(mapper.readTree("[\"6\",\"4\"]"),order.path("order"));
        service.applyCard(20L,10L,order);
        assertEquals(20,second.getSortOrder());
        assertTrue(last.getSortOrder()<first.getSortOrder());
        var delete=changes.get(0).payload().put("operation","DELETE").put("moduleType",6)
                .put("contentId",changes.get(0).contentId());
        service.applyCard(20L,10L,delete);
        assertEquals(1,second.getIsDeleted());
        assertEquals(0,first.getIsDeleted());
        assertThrows(BaseException.class,() -> service.applyCard(20L,10L,delete));
    }

    @Test void replacingNativeModuleInOneTurnProducesOneUpdate() throws Exception {
        row(5,ModuleTypeEnum.WORK,10,Map.of("items",List.of(Map.of("company","旧公司"))));
        var before=new ResumeReadService(null,repository(ResumeContentRepository.class,true)).document(10L);
        var after=before.deepCopy();
        new ResumePatch(List.of(section(null,"WORK","{}",item(null,"{\"company\":\"新公司\"}"))),List.of("5")).apply(after);
        var changes=ResumeChange.diff(before,after);
        assertEquals(1,changes.size(),changes::toString);
        assertEquals("UPDATE",changes.get(0).operation());
        assertEquals("5",changes.get(0).contentId());
        assertEquals("新公司",changes.get(0).payload().at("/moduleData/items/0/company").asText());
    }

    @Test void migrationPreservesLegacyDisplayOrderAndDraftsAndIsIdempotent(){
        row(1,ModuleTypeEnum.BASIC,0,Map.of("presentation",Map.of("sectionOrder",List.of(4,6,2,3,5,8),"fontSize","16pt")));
        row(2,ModuleTypeEnum.WORK,2,Map.of("items",List.of()));row(3,ModuleTypeEnum.PROJECT,4,Map.of("items",List.of()));
        row(4,ModuleTypeEnum.CUSTOM,6,Map.of("items",List.of(Map.of("title","A","content","<p>原始内容</p>"),Map.of("title","","content",""))));
        var service=service();service.initialize(10L,20L);
        var active=records.stream().filter(x->x.getIsDeleted()==0).sorted(Comparator.comparing(ResumeContent::getSortOrder)).toList();
        assertEquals(List.of(1,4,6,6,2,3,5,8),active.stream().map(x->x.getModuleType().getCode()).toList());
        assertEquals("<p>原始内容</p>",active.get(2).getModuleData().get("content"));
        int count=records.size();service.initialize(10L,20L);assertEquals(count,records.size());
        assertFalse(((Map<?,?>)active.get(0).getModuleData().get("presentation")).containsKey("sectionOrder"));
    }
    @Test void reorderRejectsForeignMissingDuplicateAndBasicIdsBeforeChangingAnything(){
        row(1,ModuleTypeEnum.BASIC,0,Map.of());var a=row(2,ModuleTypeEnum.WORK,10,Map.of());var b=row(3,ModuleTypeEnum.CUSTOM,20,Map.of());
        var service=service();
        for(var ids:List.of(List.of(2L),List.of(2L,2L),List.of(2L,99L),List.of(1L,2L,3L)))assertThrows(BaseException.class,()->service.reorder(10L,20L,ids));
        assertEquals(10,a.getSortOrder());assertEquals(20,b.getSortOrder());
        service.reorder(10L,20L,List.of(3L,2L));assertEquals(10,b.getSortOrder());assertEquals(20,a.getSortOrder());
        assertThrows(BaseException.class,()->service.reorder(10L,999L,List.of(2L,3L)));
    }
    @Test void updateCannotResurrectDeletedOrModifyForeignModulesAndNativeDeletionIsRejected(){
        var nativeRow=row(2,ModuleTypeEnum.WORK,10,Map.of());var deleted=row(3,ModuleTypeEnum.CUSTOM,20,Map.of());deleted.setIsDeleted((byte)1);
        var foreign=row(4,ModuleTypeEnum.CUSTOM,30,Map.of());foreign.setResumeId(99L);
        var service=service();
        assertThrows(BaseException.class,()->service.updateModule(10L,20L,3L,Map.of("title","A")));
        assertThrows(BaseException.class,()->service.updateModule(10L,20L,4L,Map.of("title","A")));
        service.deleteModule(10L,20L,2L);assertEquals(1,nativeRow.getIsDeleted());
        assertThrows(BaseException.class,()->service.createModule(10L,20L,6,Map.of("title"," ")));
    }
    @Test void newResumeInitializesSingletonBuiltinsAndCreatesIndependentCustomRows(){
        var service=service();service.initialize(10L,20L);
        assertEquals(6,records.size());assertEquals(6,records.stream().map(ResumeContent::getModuleType).distinct().count());
        var a=service.createModule(10L,20L,6,Map.of("title"," 同名 ","content","第一条"));
        var b=service.createModule(10L,20L,6,Map.of("title","同名","content","第二条"));
        assertNotEquals(a.getId(),b.getId());assertEquals("同名",a.getModuleData().get("title"));
        assertFalse(a.getModuleData().containsKey("items"));assertTrue(a.getSortOrder()<b.getSortOrder());
        service.initialize(10L,20L);assertEquals(8,records.size());
    }
}
