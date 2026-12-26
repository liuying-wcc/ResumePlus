package com.wcc.server.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.dto.AiReference;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.server.repository.ResumeContentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.DriverManager;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="AI_TEST_JDBC_URL",matches="jdbc:mysql:.*")
class ResumeSuggestionsMysqlTest {
    @Test void onlyLastSuccessfulBatchCanBeQuotedOrApplied() throws Exception {
        var env=System.getenv();
        try (var connection=DriverManager.getConnection(env.get("AI_TEST_JDBC_URL"),
                env.getOrDefault("AI_TEST_JDBC_USER","root"),env.getOrDefault("AI_TEST_JDBC_PASSWORD",""))) {
            assertTrue(connection.getCatalog().endsWith("_test"));
            var source=new SingleConnectionDataSource(connection,true);
            var db=new JdbcTemplate(source);
            var tx=new TransactionTemplate(new DataSourceTransactionManager(source));
            var fixture=new ResumeContentServiceTest();
            var honors=fixture.row(81,ModuleTypeEnum.HONORS,10,Map.of("content","原文"));
            var reads=new ResumeReadService(db,fixture.repository(ResumeContentRepository.class,true));
            var links=new ResumeConversations(db,reads);
            var service=new ResumeSuggestions(db,reads,links,fixture.service());
            var json=new ObjectMapper();
            var patch=new ResumePatch(List.of(new ResumePatch.Section("81","HONORS",
                    json.createObjectNode().put("content","联系 test@example.org"),null)),List.of());
            tx.executeWithoutResult(status -> {
                status.setRollbackOnly();
                db.update("INSERT INTO resume(id,user_id) VALUES(10,20)");
                db.update("""
                    INSERT INTO ai_conversation(id,user_id,title,title_source,model_code,last_used_at,is_deleted,created_at,updated_at)
                    VALUES(30,20,'test','USER','M',NOW(),0,NOW(),NOW()),
                          (31,20,'other','USER','M',NOW(),0,NOW(),NOW())
                    """);
                db.update("INSERT INTO resume_ai_conversation(conversation_id,resume_id,user_id) VALUES(31,10,20)");
                String last=null;
                for (String req:List.of("a","b","c")) {
                    var q=new ResumeReadService.Query(20L,10L,req);
                    db.update("""
                        INSERT INTO ai_run(user_id,conversation_id,request_id,client_message_id,request_hash,model_code,
                           status,active_until,started_at,created_at,updated_at)
                        VALUES(20,30,?,?,'hash','M','RUNNING',UTC_TIMESTAMP()+INTERVAL 5 MINUTE,NOW(),NOW(),NOW())
                        """,req,req);
                    var bound=service.bind(q,30L,last==null?List.of():List.of(
                            new AiReference("RESUME","81"), new AiReference("SUGGESTION",last)));
                    if (last!=null) {
                        assertTrue(bound.toString().contains("[已隐藏]"));
                        assertFalse(bound.toString().contains("example.org"));
                        assertEquals("SUGGESTION",service.read(q,last).get("source"));
                    }
                    service.submit(q,patch);
                    assertEquals(1,service.submit(q,patch).get("suggestionCount"));
                    assertTrue(service.list(20L,10L,30L).isEmpty());
                    db.update("UPDATE ai_run SET status=? WHERE request_id=?", req.equals("b")?"CANCELLED":"SUCCEEDED",req);
                    var cards=service.list(20L,10L,30L);
                    assertEquals(1,cards.size());
                    var id=cards.get(0).path("id").asText();
                    if (req.equals("b")) assertEquals(last,id);
                    if (req.equals("c")) assertNotEquals(last,id);
                    last=id;
                }
                long key=Long.parseLong(last);
                assertThrows(BaseException.class,()->service.resolve(21L,10L,30L,key,true));
                assertThrows(BaseException.class,()->service.resolve(20L,10L,31L,key,true));
                assertThrows(BaseException.class,()->service.resolve(20L,10L,31L,key,false));
                assertTrue(service.list(20L,10L,31L).isEmpty());
                // 同请求中的另一条建议可单独忽略，不得写入正式简历。
                db.update("""
                    INSERT INTO resume_ai_suggestion(user_id,resume_id,conversation_id,request_id,operation,payload)
                    VALUES(20,10,30,'c','REORDER',JSON_OBJECT('order',JSON_ARRAY('81')))
                    """);
                long skip=service.list(20L,10L,30L).get(1).path("id").asLong();
                service.resolve(20L,10L,30L,skip,false);
                assertEquals(0,db.queryForObject("SELECT count(*) FROM resume_ai_suggestion WHERE id=?",Integer.class,skip));
                assertEquals("原文",honors.getModuleData().get("content"));
                assertEquals(1,service.list(20L,10L,30L).size());
                honors.setModuleData(Map.of("content","手改"));
                service.resolve(20L,10L,30L,key,true);
                assertEquals("联系 test@example.org",honors.getModuleData().get("content"));
                assertThrows(BaseException.class,()->service.resolve(20L,10L,30L,key,true));
                assertTrue(service.list(20L,10L,30L).isEmpty());
                links.cleanup();
                assertEquals(0,db.queryForObject("SELECT count(*) FROM resume_ai_suggestion WHERE resume_id=10",Integer.class));
            });
        }
    }
}
