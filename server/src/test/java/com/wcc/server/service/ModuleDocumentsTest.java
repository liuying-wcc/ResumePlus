package com.wcc.server.service;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.utils.ModuleDocuments;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class ModuleDocumentsTest {
    private ResumeContent row(long id, ModuleTypeEnum type, int order, String text) {
        return ResumeContent.builder().id(id).moduleType(type).sortOrder(order).moduleData(Map.of("title","同名","content",text)).isDeleted((byte)0).build();
    }
    @Test void documentRetainsSameTypeModulesAndMixedOrderAndExcludesDeletedRecords() {
        var a=row(11,ModuleTypeEnum.CUSTOM,30,"first");
        var b=row(12,ModuleTypeEnum.WORK,20,"work");
        var c=row(13,ModuleTypeEnum.CUSTOM,10,"second");
        var deleted=row(14,ModuleTypeEnum.CUSTOM,0,"deleted");deleted.setIsDeleted((byte)1);
        var document=ModuleDocuments.pack(List.of(a,b,c,deleted));
        var rows=(List<?>)document.get("content");
        assertEquals(3,rows.size());assertEquals(13L,((Map<?,?>)rows.get(0)).get("id"));
        var score=ModuleDocuments.scoring(document);
        assertTrue(score.containsKey("custom:11"));assertTrue(score.containsKey("custom:13"));
        assertFalse(score.containsKey("schemaVersion"));assertFalse(score.containsKey("sortOrder"));
    }
    @Test void basicReadsVersionedAndHistoricalSnapshotsWithoutMutatingEither() {
        var old=Map.<String,Object>of("1",Map.of("name","历史姓名"));
        assertEquals("历史姓名",ModuleDocuments.basic(old).get("name"));
        var basic=ResumeContent.builder().id(1L).moduleType(ModuleTypeEnum.BASIC).moduleData(Map.of("name","新姓名")).sortOrder(0).build();
        assertEquals("新姓名",ModuleDocuments.basic(ModuleDocuments.pack(List.of(basic))).get("name"));
        assertEquals(1,old.size());
    }
    @Test void hiddenHeaderIsPrivateButRecoverable() {
        var row=ResumeContent.builder().id(1L).moduleType(ModuleTypeEnum.BASIC).sortOrder(0)
                .moduleData(Map.of("name","测试","email","a@example.com","phone","123","photoUrl","private",
                        "intent",Map.of("city","上海"),"presentation",Map.of("fontSize",14),"headerHidden",true)).build();
        var shared=ModuleDocuments.basic(ModuleDocuments.pack(List.of(row),"zh-CN"));
        assertEquals(Map.of("headerHidden",true,"presentation",Map.of("fontSize",14),"language","zh-CN"),shared);
        var original=ModuleDocuments.basic(ModuleDocuments.pack(List.of(row)));
        assertEquals("a@example.com",original.get("email"));
        assertEquals(row.getModuleData(),original);
    }
}
