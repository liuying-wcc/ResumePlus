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
    ResumeContentService service(){return new ResumeContentServiceImpl(repository(ResumeRepository.class,false),repository(ResumeContentRepository.class,true),null);}
    ResumeContent row(long id,ModuleTypeEnum type,int order,Map<String,Object> data){var c=ResumeContent.builder().id(id).resumeId(10L).moduleType(type).sortOrder(order).moduleData(new HashMap<>(data)).build();records.add(c);return c;}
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
