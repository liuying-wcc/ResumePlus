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
    @Test void localPatchUsesVisibleOriginalAndPreservesOtherRows() throws Exception {
        var json=new com.fasterxml.jackson.databind.ObjectMapper();
        var doc=(com.fasterxml.jackson.databind.node.ObjectNode)json.readTree("""
                {"content":[{"id":"81","moduleType":4,"moduleData":{"items":[
                {"description":"第一段"},{"description":"<p>维护接口</p>","name":"项目"}]}}]}
                """);
        var target=new ResumePatch.Target("81",2,"description","UPDATE");
        var change=new ResumePatch.Change(target,json.valueToTree("维护接口"),json.valueToTree("负责接口维护"));
        new ResumePatch(List.of(target),List.of(change)).apply(doc,"只润色第二段项目经历");
        assertEquals("第一段",doc.at("/content/0/moduleData/items/0/description").asText());
        assertEquals("<p>负责接口维护</p>",doc.at("/content/0/moduleData/items/1/description").asText());
        assertEquals("项目",doc.at("/content/0/moduleData/items/1/name").asText());
        assertThrows(BaseException.class,()->new ResumePatch(List.of(target),List.of(change)).apply(doc,"第二段"));
        var falseFact=new ResumePatch.Change(target,json.valueToTree("负责接口维护"),json.valueToTree("性能提升50%"));
        assertThrows(BaseException.class,()->new ResumePatch(List.of(target),List.of(falseFact)).apply(doc,"润色"));
        assertThrows(BaseException.class,()->new ResumePatch(List.of(target),List.of(falseFact)).apply(doc,"第一段提升50%"));
        var forbidden=new ResumePatch.Target("81",2,"presentation","UPDATE");
        assertThrows(BaseException.class,()->new ResumePatch(List.of(forbidden),List.of(change)).apply(doc,"润色"));
    }

    @Test void numberedRichTextSurvivesSuccessiveEditsWithoutBlankLines() throws Exception {
        var json=new com.fasterxml.jackson.databind.ObjectMapper();
        var doc=(com.fasterxml.jackson.databind.node.ObjectNode)json.readTree("""
                {"content":[{"id":"81","moduleType":4,"moduleData":{"items":[{"description":""}]}}]}
                """);
        var item=(com.fasterxml.jackson.databind.node.ObjectNode)doc.at("/content/0/moduleData/items/0");
        item.put("description","<ol><li><b>开发</b>接口</li><li>维护服务</li></ol>");
        var target=new ResumePatch.Target("81",1,"description","UPDATE");
        var old=List.of("开发","接口","维护服务");
        assertEquals(old,((Map<?,?>)ResumeReadService.clean(json.convertValue(item,Map.class))).get("description"));
        var change=new ResumePatch.Change(target,json.valueToTree(old),
                json.valueToTree(List.of("开发","业务接口","2. 维护\n\n后端服务")));
        new ResumePatch(List.of(target),List.of(change)).apply(doc,"润色第一段项目经历");
        assertEquals("<ol><li><b>开发</b>业务接口</li><li>维护 后端服务</li></ol>",item.get("description").asText());
        var rich=new ResumeRichText(item.get("description").asText());
        assertEquals("<ol><li><b>开发</b>接口</li><li>维护服务</li></ol>",rich.merge(json.valueToTree(old),""));
        assertThrows(BaseException.class,()->rich.merge(json.valueToTree("丢失列表结构"),""));
        assertThrows(BaseException.class,()->rich.merge(json.valueToTree(List.of("开发"," ","维护服务")),""));
    }

    @Test void handwrittenNumbersAndLineBreaksAreStable() {
        var json=new com.fasterxml.jackson.databind.ObjectMapper();
        var rich=new ResumeRichText("<p>1、编写接口</p><p><br></p><div>&nbsp;</div><p>（二）测试</p>");
        assertEquals("<p>1、开发接口</p><p>（二）补充测试</p>",
                rich.merge(json.valueToTree(List.of("开发接口","3. 补充测试")),""));
        var mixed=new ResumeRichText("<div>1.1 开发</div>\n<br>\n<div>1.2 维护</div>");
        assertEquals("<div>1.1 开发接口</div><div>1.2 维护系统</div>",
                mixed.merge(json.valueToTree(List.of("开发接口","维护系统")),""));
        var lines=new ResumeRichText("①开发<br><br>②维护<br>");
        assertEquals("①开发接口<br>②日常维护",lines.merge(json.valueToTree("开发接口\n\n日常维护"),""));
        assertEquals("1. 开发接口<br>2. 维护系统",new ResumeRichText("1. 开发\n\n2. 维护")
                .merge(json.valueToTree(List.of("开发接口","维护系统")),""));
    }

    @Test void entryInsertAndDeleteRequireExplicitScopeAndOriginal() throws Exception {
        var json=new com.fasterxml.jackson.databind.ObjectMapper();
        var doc=(com.fasterxml.jackson.databind.node.ObjectNode)json.readTree("""
                {"content":[{"id":"81","moduleType":4,"moduleData":{"items":[]}}]}
                """);
        var entry=json.readTree("{\"name\":\"简历平台\"}");
        var add=new ResumePatch.Target("81",1,"items","ADD");
        var insertion=new ResumePatch(List.of(add),List.of(new ResumePatch.Change(add,null,entry)));
        assertThrows(BaseException.class,()->insertion.apply(doc,"介绍简历平台"));
        insertion.apply(doc,"新增项目经历简历平台");
        var remove=new ResumePatch.Target("81",1,"items","DELETE");
        var deletion=new ResumePatch(List.of(remove),List.of(new ResumePatch.Change(remove,entry,null)));
        assertThrows(BaseException.class,()->deletion.apply(doc,"润色第一段项目经历"));
        assertEquals(1,doc.at("/content/0/moduleData/items").size());
        deletion.apply(doc,"删除第一段项目经历");
        assertTrue(doc.at("/content/0/moduleData/items").isEmpty());
    }

    @Test void firstPatchKeepsOriginalAndRestoresItAfterCustomModuleChanges() {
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
        var json=new com.fasterxml.jackson.databind.ObjectMapper();
        var target=new ResumePatch.Target("81",1,"description","UPDATE");
        var patch=new ResumePatch(List.of(target),List.of(new ResumePatch.Change(target,
                json.valueToTree("原文"),json.valueToTree("改写后的文字"))));
        var query=new ResumeReadService.Query(20L,10L,"run",null,null,null,null,null,versions.baseline(10,20,null));
        var merged=versions.merge(query,patch,"润色第一段项目经历");
        db.original=merged.get("original").toString();
        assertTrue(db.original.contains("<ol><li>原文</li></ol>"));
        assertTrue(merged.get("document").toString().contains("改写后的文字"));
        assertFalse(versions.merge(query,patch,"润色第一段项目经历").containsKey("original"));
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
            int adoptions;
            @Override public int update(String sql,Object... args) {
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
                            case "getString" -> a[0].equals(1) ? """
                                {"schemaVersion":2,"content":[{"id":"81","sortOrder":10,"moduleType":4,
                                "moduleData":{"items":[{"description":"候选"}]}}],"templateId":null,"style":null,"language":"zh-CN"}
                                """ : a[0].equals(4) ? (adoptions==0 ? "PENDING" : "ADOPTED") : "initial";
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
        assertThrows(BaseException.class,()->service.deleteModule(10L,20L,2L));assertEquals(0,nativeRow.getIsDeleted());
        assertThrows(BaseException.class,()->service.createModule(10L,20L,Map.of("title"," ")));
    }
    @Test void newResumeInitializesSingletonBuiltinsAndCreatesIndependentCustomRows(){
        var service=service();service.initialize(10L,20L);
        assertEquals(6,records.size());assertEquals(6,records.stream().map(ResumeContent::getModuleType).distinct().count());
        var a=service.createModule(10L,20L,Map.of("title"," 同名 ","content","第一条"));
        var b=service.createModule(10L,20L,Map.of("title","同名","content","第二条"));
        assertNotEquals(a.getId(),b.getId());assertEquals("同名",a.getModuleData().get("title"));
        assertFalse(a.getModuleData().containsKey("items"));assertTrue(a.getSortOrder()<b.getSortOrder());
        service.initialize(10L,20L);assertEquals(8,records.size());
    }
}
