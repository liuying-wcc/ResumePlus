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

    @Test void candidateSectionsMaskPrivateFieldsAndPreserveFalse() throws Exception {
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

    @Test void pythonWireFormatSupportsSubsequentCandidateEdits() throws Exception {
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

    @Test void firstPatchKeepsOriginalAndRestoresItAfterCustomModuleChanges() throws Exception {
        var project=row(81,ModuleTypeEnum.PROJECT,10,Map.of("items",List.of(Map.of("description","<ol><li>原文</li></ol>"))));
        var custom=row(82,ModuleTypeEnum.CUSTOM,20,Map.of("title","补充","content","原始内容"));
        resume.setLanguage("zh-CN");
        var resumes=(ResumeRepository)Proxy.newProxyInstance(ResumeRepository.class.getClassLoader(),
                new Class<?>[]{ResumeRepository.class},(p,m,a)->switch(m.getName()){
                    case "getById" -> resume;
                    case "updateById" -> true;
                    default -> throw new UnsupportedOperationException(m.getName());
                });
        var db=new org.springframework.jdbc.core.JdbcTemplate() {
            String original;
            @Override public <T> T queryForObject(String sql,Class<T> type,Object... args) {
                return type.cast(original!=null);
            }
            @Override public <T> List<T> query(String sql,org.springframework.jdbc.core.RowMapper<T> mapper,Object... args) {
                var rs=(java.sql.ResultSet)Proxy.newProxyInstance(java.sql.ResultSet.class.getClassLoader(),
                        new Class<?>[]{java.sql.ResultSet.class},(p,m,a)->switch(m.getName()){
                            case "getString" -> a[0].equals(1) ? original : a[0].equals(4) ? "ORIGINAL" : "hash";
                            case "getInt" -> 1;
                            default -> throw new UnsupportedOperationException(m.getName());
                        });
                try {return List.of(mapper.mapRow(rs,0));}
                catch(java.sql.SQLException e){throw new AssertionError(e);}
            }
        };
        var versions=new ResumeVersions(db,resumes,repository(ResumeContentRepository.class,true));
        var other=section("82","CUSTOM","{}");
        var patch=new ResumePatch(List.of(section("81","PROJECT","{}",item(1,"{\"description\":\"改写后的文字\"}")),other),List.of());
        var query=new ResumeReadService.Query(20L,10L,"run",null,versions.baseline(10,20,null));
        var same=new ResumePatch(List.of(section("81","PROJECT","{}",item(1,"{}")),other),List.of());
        assertEquals(Map.of("unchanged",true),versions.merge(query,same));
        var merged=versions.merge(query,patch);
        db.original=merged.get("original").toString();
        assertTrue(db.original.contains("<ol><li>原文</li></ol>"));
        assertTrue(merged.get("document").toString().contains("改写后的文字"));
        assertFalse(versions.merge(query,patch).containsKey("original"));
        project.getModuleData().put("items",List.of(Map.of("description","改写后的文字")));
        custom.setIsDeleted((byte)1);
        var added=row(83,ModuleTypeEnum.CUSTOM,20,Map.of("title","后来新增","content","新内容"));
        var detail=versions.detail(10,20,1,null);
        assertEquals(true,detail.get("original"));
        versions.apply(10,20,1,(String)detail.get("currentHash"),null);
        assertTrue(project.getModuleData().toString().contains("<ol><li>原文</li></ol>"));
        assertEquals(0,custom.getIsDeleted());
        assertEquals(1,added.getIsDeleted());
        assertEquals(db.original,versions.detail(10,20,1,null).get("official").toString());
    }

    @Test void versionApplicationChecksOwnerBaselineAndStaleReplay() {
        var row=row(81,ModuleTypeEnum.PROJECT,10,Map.of("items",List.of(Map.of("description","原文"))));
        var resumes=(ResumeRepository)Proxy.newProxyInstance(ResumeRepository.class.getClassLoader(),
                new Class<?>[]{ResumeRepository.class},(p,m,a)->switch(m.getName()){
                    case "getById" -> resume;
                    case "updateById" -> true;
                    default -> throw new UnsupportedOperationException(m.getName());
                });
        var db=new org.springframework.jdbc.core.JdbcTemplate() {
            String document="""
                {"schemaVersion":2,"content":[{"id":"81","sortOrder":10,"moduleType":4,
                "moduleData":{"items":[{"description":"候选"}]}},
                {"id":"-33","sortOrder":20,"moduleType":6,"moduleData":{"title":"个人优势","content":"<p>测试</p>"}}],
                "templateId":null,"style":null,"language":"zh-CN"}
                """;
            int adoptions;
            @Override public int update(String sql,Object... args) {
                if(sql.contains("SET document_json=")) {
                    assertEquals(1,adoptions);
                    document=args[0].toString();
                    assertFalse(document.contains("-33"));
                    return 1;
                }
                assertTrue(sql.contains("adopted_at=COALESCE"));
                assertArrayEquals(new Object[]{5L,10L,20L},args);
                adoptions++;
                return 1;
            }
            @Override public <T> List<T> query(String sql,org.springframework.jdbc.core.RowMapper<T> mapper,Object... args) {
                assertTrue(sql.contains("v.conversation_id=?") && sql.contains("c.is_deleted=0"));
                if(!Arrays.equals(args,new Object[]{5L,10L,20L,adoptions==0 ? 9L : null})) return List.of();
                var rs=(java.sql.ResultSet)Proxy.newProxyInstance(java.sql.ResultSet.class.getClassLoader(),
                        new Class<?>[]{java.sql.ResultSet.class},(p,m,a)->switch(m.getName()){
                            case "getString" -> a[0].equals(1) ? document : a[0].equals(4) ? (adoptions==0 ? "PENDING" : "ADOPTED") : "initial";
                            case "getInt" -> 1;
                            default -> throw new UnsupportedOperationException(m.getName());
                        });
                try {return List.of(mapper.mapRow(rs,0));}
                catch(java.sql.SQLException e){throw new AssertionError(e);}
            }
        };
        resume.setLanguage("zh-CN");
        var versions=new ResumeVersions(db,resumes,repository(ResumeContentRepository.class,true));
        var guard=new ResumeReadService(db,versions){
            @Override public void writable(Long id,Long uid) {}
        };
        String hash=versions.baseline(10,20,null);
        assertThrows(BaseException.class,()->versions.detail(10,20,5,null));
        assertThrows(BaseException.class,()->guard.apply(10,20,5,hash,8L));
        assertEquals("PENDING",versions.detail(10,20,5,9L).get("status"));
        assertThrows(BaseException.class,()->guard.apply(10,20,5,"stale",9L));
        assertEquals(0,db.adoptions);
        assertThrows(BaseException.class,()->versions.detail(10,21,5,null));
        assertThrows(BaseException.class,()->versions.detail(10,20,6,null));
        assertEquals("原文",((Map<?,?>)((List<?>)row.getModuleData().get("items")).get(0)).get("description"));
        guard.apply(10,20,5,hash,9L);
        assertEquals("ADOPTED",versions.detail(10,20,5,null).get("status"));
        var applied=resume.getUpdateTime();
        guard.apply(10,20,5,hash,null);
        assertEquals(applied,resume.getUpdateTime());
        assertEquals(1,db.adoptions);
        assertEquals(2,records.size());
        assertEquals("个人优势",records.get(1).getModuleData().get("title"));
        assertTrue(db.document.contains(records.get(1).getId().toString()));
        row.getModuleData().put("items",List.of(Map.of("description","手动编辑")));
        assertThrows(BaseException.class,()->guard.apply(10,20,5,hash,null));
        assertTrue(row.getModuleData().toString().contains("手动编辑"));
        guard.apply(10,20,5,(String)versions.detail(10,20,5,null).get("currentHash"),null);
        assertTrue(row.getModuleData().toString().contains("候选"));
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
