package com.wcc.server.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.server.ServerApplication;
import com.wcc.server.security.JwtUtils;
import com.wcc.server.utils.RedisKeys;
import com.wcc.server.utils.RedisUtils;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** 使用本地开发依赖和独立随机端口；仅写入自建负数 ID 测试记录，结束后精确清理。 */
@EnabledIfSystemProperty(named = "resumeplus.apiTests", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ChangedApiIntegrationTest {
    ServletWebServerApplicationContext app;
    JdbcTemplate db;
    ObjectMapper json;
    RedisUtils redis;
    final HttpClient http = HttpClient.newHttpClient();
    final long id = -System.currentTimeMillis() * 1000;
    String applicant, recruiter, stranger, endpoint, snapshot;
    int requests;

    @BeforeAll void start() throws Exception {
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(ServerApplication.class)
                .run("--server.port=0", "--server.address=127.0.0.1", "--logging.level.root=ERROR", "--spring.main.banner-mode=off",
                        "--mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl");
        db = app.getBean(JdbcTemplate.class);
        json = app.getBean(ObjectMapper.class);
        redis = app.getBean(RedisUtils.class);
        endpoint = "http://127.0.0.1:" + app.getWebServer().getPort();
        JwtUtils jwt = app.getBean(JwtUtils.class);
        applicant = jwt.generateAccessToken(id, "APPLICANT");
        recruiter = jwt.generateAccessToken(id - 1, "RECRUITER");
        stranger = jwt.generateAccessToken(id - 2, "RECRUITER");
        try {
            for (int i = 0; i < 3; i++) db.update("INSERT INTO sys_user(id,user_name,pass_word,user_type,status,create_time,is_deleted) VALUES(?,?,?,?,1,NOW(),0)",
                    id-i, "api_contract_" + (id-i), app.getBean(PasswordEncoder.class).encode("fixture-unused"), i == 0 ? 1 : 2);
            db.update("INSERT INTO applicant(id,user_id,gender,is_deleted) VALUES(?,?,0,0)", id, id);
            db.update("INSERT INTO company(id,company_name,auth_status,is_deleted) VALUES(?,?,2,0)", id, "api_contract_" + id);
            db.update("INSERT INTO recruiter(id,user_id,company_id,is_deleted) VALUES(?,?,?,0),(?,?,?,0)", id,id-1,id,id-1,id-2,id);
            db.update("INSERT INTO resume(id,user_id,title,language,is_deleted) VALUES(?,?,'API contract fixture','zh-CN',0)", id,id);
            db.update("INSERT INTO job(id,recruiter_id,company_id,title,status,is_deleted) VALUES(?,?,?,'API contract fixture',1,0)", id,id,id);
            db.update("INSERT INTO application(id,applicant_id,resume_id,job_id,recruiter_id,status,is_favorite,is_deleted) VALUES(?,?,?,?,?,1,0,0)",id,id,id,id,id);
            snapshot = json.writeValueAsString(Map.of("schemaVersion",2,"content",List.of(
                    Map.of("id",1,"moduleType",1,"sortOrder",0,"moduleData",Map.of("name","接口测试候选人","phone","13812345678","email","fixture@example.test","address","上海市测试路99号","city","上海")),
                    Map.of("id",2,"moduleType",6,"sortOrder",1,"moduleData",Map.of("title","补充","content","<a href='tel:13812345678'>138-1234-5678</a> 上海市测试路99号")),
                    Map.of("id",3,"moduleType",1,"sortOrder",2,"moduleData",Map.of("phone","123")))));
            db.update("INSERT INTO application_snapshot(id,application_id,resume_data_json,is_deleted) VALUES(?,?,?,0)",id,id,snapshot);
            db.update("INSERT INTO interview(id,application_id,interview_time,status,is_deleted) VALUES(?,?,NOW(),0,0)",id,id);
            db.update("INSERT INTO recruiter_vip_privilege(id,user_id,package_type,max_job_count,daily_resume_limit,can_view_phone,expire_time,is_deleted) VALUES(?,?,1,10,100,0,DATE_ADD(NOW(),INTERVAL 1 DAY),0)",id,id-1);
        } catch (Exception e) { cleanup(); throw e; }
    }

    record Reply(int status, JsonNode body) {}
    Reply call(String method, String path, String token, String body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create(endpoint + path)).timeout(Duration.ofSeconds(15));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        var response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        requests++;
        return new Reply(response.statusCode(), json.readTree(response.body()));
    }
    JsonNode expect(String method, String path, String token, String body, int status, int code) throws Exception {
        var result = call(method,path,token,body);
        assertEquals(status,result.status(), method + " " + path + " " + result.body());
        assertEquals(code,result.body().path("code").asInt());
        return result.body().path("data");
    }
    String details() { return "/recruiter/applications/" + id; }
    String privacy() { return "/applicant/resumes/" + id + "/privacy"; }
    void setPrivacy(int phone, int address) throws Exception {
        expect("PUT",privacy(),applicant,"{\"phoneVisible\":"+phone+",\"addressVisible\":"+address+"}",200,200);
    }
    void assertHidden(JsonNode result) {
        String text = result.toString();
        assertFalse(text.contains("13812345678"));
        assertFalse(text.contains("138-1234-5678"));
        assertFalse(text.contains("tel:"));
        assertFalse(result.path("snapshotModules").toString().contains("\"123\""));
        assertEquals("fixture@example.test",result.path("candidateEmail").asText());
    }

    @Test @Order(1) void detailsEnforceRoleOwnershipAndProtectTheEntireSnapshot() throws Exception {
        expect("GET",details(),null,null,401,401);
        expect("GET",details(),applicant,null,403,403);
        expect("GET",details(),stranger,null,404,404);
        expect("GET","/applicant/applications/"+id,recruiter,null,403,403);
        JsonNode hidden = expect("GET",details(),recruiter,null,200,200);
        assertHidden(hidden);
        assertEquals(1,hidden.path("interviews").size());
        JsonNode owner = expect("GET","/applicant/applications/"+id,applicant,null,200,200);
        assertEquals("13812345678",owner.path("candidatePhone").asText());
        assertEquals(json.readTree(snapshot),json.readTree(db.queryForObject("SELECT resume_data_json FROM application_snapshot WHERE id=?",String.class,id)));
        db.update("UPDATE application SET is_deleted=1 WHERE id=?",id);
        expect("GET",details(),recruiter,null,404,404);
        db.update("UPDATE application SET is_deleted=0 WHERE id=?",id);
    }

    @Test @Order(2) void privacySettingsValidatePersistAndCombineWithEntitlementsAndCertification() throws Exception {
        JsonNode defaults = expect("GET",privacy(),applicant,null,200,200);
        assertEquals(2,defaults.path("phoneVisible").asInt());
        expect("GET",privacy(),recruiter,null,403,403);
        // 同角色的非本人也不能读写设置。
        String foreign = app.getBean(JwtUtils.class).generateAccessToken(id-2,"APPLICANT");
        expect("GET",privacy(),foreign,null,404,404);
        expect("PUT",privacy(),foreign,"{\"phoneVisible\":0,\"addressVisible\":0}",404,404);
        expect("PUT",privacy(),applicant,"{\"phoneVisible\":3,\"addressVisible\":0}",400,4001);
        expect("PUT",privacy(),applicant,"{}",400,4001);
        expect("PUT",privacy(),applicant,"{",400,4001);
        expect("GET","/applicant/resumes/not-a-number/privacy",applicant,null,400,4001);
        expect("DELETE",privacy(),applicant,null,405,405);
        setPrivacy(0,1);
        JsonNode settings = expect("GET",privacy(),applicant,null,200,200);
        assertEquals(0,settings.path("phoneVisible").asInt());
        assertEquals(1,settings.path("addressVisible").asInt());
        assertNotNull(db.queryForObject("SELECT privacy_setting_id FROM resume WHERE id=?",Long.class,id));
        db.update("UPDATE recruiter_vip_privilege SET can_view_phone=1 WHERE id=?",id);
        JsonNode hidden = expect("GET",details(),recruiter,null,200,200);
        assertHidden(hidden);
        assertFalse(hidden.toString().contains("上海市测试路99号"));
        assertEquals("上海",hidden.path("snapshotModules").path("content").get(0).path("moduleData").path("address").asText());
        setPrivacy(1,2);
        assertEquals("13812345678",expect("GET",details(),recruiter,null,200,200).path("candidatePhone").asText());
        db.update("UPDATE company SET auth_status=0 WHERE id=?",id);
        assertHidden(expect("GET",details(),recruiter,null,200,200));
        setPrivacy(2,2);
        assertEquals("13812345678",expect("GET",details(),recruiter,null,200,200).path("candidatePhone").asText());
        db.update("UPDATE recruiter_vip_privilege SET can_view_phone=0 WHERE id=?",id);
        assertHidden(expect("GET",details(),recruiter,null,200,200));
        // 隐私变化只影响外发数据，不影响求职者自己的原始快照。
        assertEquals("13812345678",expect("GET","/applicant/applications/"+id,applicant,null,200,200).path("candidatePhone").asText());
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM resume_privacy WHERE resume_id=?",Integer.class,id));
    }

    @Test @Order(3) void legacySnapshotsAndViewQuotaUseTheSameProtection() throws Exception {
        String legacy = "{\"1\":{\"name\":\"候选人\",\"phone\":\"12\"},\"6\":{\"content\":\"联系12\"}}";
        db.update("UPDATE application_snapshot SET resume_data_json=? WHERE id=?",legacy,id);
        JsonNode result = expect("GET",details(),recruiter,null,200,200);
        assertFalse(result.toString().contains("联系12"));
        assertNotEquals("12",result.path("candidatePhone").asText());
        db.update("UPDATE application_snapshot SET resume_data_json=? WHERE id=?",snapshot,id);
        db.update("UPDATE recruiter_vip_privilege SET daily_resume_limit=0 WHERE id=?",id);
        expect("GET",details(),recruiter,null,429,4029);
        db.update("UPDATE recruiter_vip_privilege SET daily_resume_limit=100 WHERE id=?",id);
    }

    @Test @Order(4) void businessConflictsAndSharePasswordErrorsHaveCorrectHttpStatus() throws Exception {
        expect("POST","/applicant/applications",applicant,"{\"jobId\":"+id+",\"resumeId\":"+id+"}",409,4091);
        expect("POST","/applicant/resumes",applicant,"{}",400,4001);
        expect("GET","/applicant/resumes/"+(id-999),applicant,null,404,404);
        JsonNode share = expect("POST","/applicant/resumes/"+id+"/share",applicant,"{\"password\":\"fixture-password\",\"expireDays\":1}",200,200);
        String code = share.path("code").asText();
        if (code.isEmpty()) code = share.path("shareCode").asText();
        expect("POST","/share/query",null,"{\"code\":\""+code+"\"}",403,4010);
        expect("POST","/share/query",null,"{\"code\":\""+code+"\",\"password\":\"wrong\"}",403,4010);
        expect("POST","/share/query",null,"{\"code\":\"missing-fixture\"}",404,404);
        db.update("UPDATE resume_share SET expire_time=DATE_SUB(NOW(),INTERVAL 1 DAY) WHERE resume_id=?",id);
        expect("POST","/share/query",null,"{\"code\":\""+code+"\"}",404,4011);
    }

    @Test @Order(5) void packageCapacityAndPurchasedCreditsAreNotRateLimits() throws Exception {
        db.update("UPDATE company SET auth_status=2 WHERE id=?",id);
        db.update("UPDATE recruiter_vip_privilege SET max_job_count=0 WHERE id=?",id);
        expect("POST","/recruiter/jobs",recruiter,"{\"title\":\"容量测试\",\"jobType\":1}",409,4094);
        db.update("INSERT INTO vip_privilege(id,user_id,level,ai_credits,expire_time,is_deleted) VALUES(?,?,1,0,DATE_ADD(NOW(),INTERVAL 1 DAY),0)",id,id);
        expect("POST","/applicant/diagnosis/"+id+"/polish",applicant,"{\"text\":\"接口测试文本\"}",403,4031);
    }

    @AfterAll void cleanup() {
        if (db != null) {
            for (String table : List.of("resume_share","resume_content","diagnosis","resume_privacy")) db.update("DELETE FROM "+table+" WHERE resume_id=?",id);
            for (String table : List.of("interview","application_snapshot","application","job","resume","recruiter_vip_privilege","vip_privilege","applicant","company")) db.update("DELETE FROM "+table+" WHERE id=?",id);
            db.update("DELETE FROM recruiter WHERE id IN (?,?)",id,id-1);
            db.update("DELETE FROM sys_user WHERE id IN (?,?,?)",id,id-1,id-2);
        }
        if (redis != null) redis.delete(RedisKeys.dailyResumeView(id-1,LocalDate.now()));
        if (app != null) app.close();
        System.out.println("Changed API integration HTTP requests: " + requests + "; isolated fixtures cleaned.");
    }
}
