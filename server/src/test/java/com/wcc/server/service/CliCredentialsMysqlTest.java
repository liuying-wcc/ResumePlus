package com.wcc.server.service;

import com.wcc.common.exception.BaseException;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "AI_TEST_JDBC_URL", matches = "jdbc:mysql:.*")
class CliCredentialsMysqlTest {
    @Test
    void requiresCurrentOwnerAndLiveReadScope() throws Exception {
        var env = System.getenv();
        try (var connection = DriverManager.getConnection(env.get("AI_TEST_JDBC_URL"),
                env.get("AI_TEST_JDBC_USER"), env.get("AI_TEST_JDBC_PASSWORD"))) {
            assertTrue(connection.getCatalog().endsWith("_test"));
            var db = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
            // Connection-local copies shadow the original tables and disappear on close.
            for (String table : java.util.List.of("sys_user", "cli_credential")) {
                String ddl = db.queryForObject("SHOW CREATE TABLE " + table, (rs, row) -> rs.getString(2));
                db.execute(ddl.replaceFirst("CREATE TABLE", "CREATE TEMPORARY TABLE"));
            }
            db.update("""
                    INSERT INTO sys_user(id,user_name,pass_word,user_type,status,owner_slot,create_time)
                    VALUES (1,'fixture','unused',1,1,1,NOW())
                    """);
            var credentials = new CliCredentials(db);
            var token = credentials.issue(1);
            assertEquals(1L, credentials.owner(token));
            assertNull(credentials.owner(token + "x"));
            assertFalse(credentials.list(1).toString().contains(token));
            assertTrue(credentials.list(2).isEmpty());
            var id = ((Number) credentials.list(1).get(0).get("id")).longValue();
            assertThrows(BaseException.class, () -> credentials.revoke(2, id));
            db.update("UPDATE sys_user SET owner_slot=NULL WHERE id=1");
            assertNull(credentials.owner(token));
            db.update("UPDATE sys_user SET owner_slot=1 WHERE id=1");
            db.update("UPDATE cli_credential SET scopes='write' WHERE id=?", id);
            assertNull(credentials.owner(token));
            db.update("UPDATE cli_credential SET scopes='read' WHERE id=?", id);
            assertEquals(1L, credentials.owner(token));
            credentials.revoke(1, id);
            assertNull(credentials.owner(token));
            var expired = credentials.issue(1);
            db.update("UPDATE cli_credential SET expires_at=UTC_TIMESTAMP() WHERE user_id=1");
            assertNull(credentials.owner(expired));
            assertTrue(credentials.list(1).isEmpty());
        }
    }
}
