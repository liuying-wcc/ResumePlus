package com.wcc.server.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.context.UserContext;
import com.wcc.server.config.properties.JwtProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import java.io.*;
import java.lang.reflect.Proxy;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SecurityDependencyTest {
    @Test void authenticationDependencyFailuresDoNotMasqueradeAsExpiredLogin() throws Exception {
        var properties = new JwtProperties();
        properties.setSecret("fixture-signing-key-only-012345678901234567890123456789");
        var jwt = new JwtUtils(properties);
        String token = jwt.generateAccessToken(1L,"APPLICANT");
        for (RuntimeException failure : List.of(new RedisConnectionFailureException("secret backend"),new QueryTimeoutException("secret backend"))) {
            var blacklist = new TokenBlacklistService(null,jwt) {
                @Override public boolean isBlacklisted(String id) { throw failure; }
            };
            var filter = new JwtAuthenticationFilter(jwt,blacklist,new ObjectMapper(),null,null);
            var request = (HttpServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{HttpServletRequest.class},
                    (proxy,method,args) -> switch(method.getName()) {
                        case "getHeader" -> "Authorization".equals(args[0]) ? "Bearer " + token : null;
                        case "getRequestURI" -> "/applicant/resumes";
                        default -> null;
                    });
            StringWriter body = new StringWriter();
            int[] status = {0};
            var response = (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{HttpServletResponse.class},
                    (proxy,method,args) -> {
                        if (method.getName().equals("setStatus")) status[0] = (int) args[0];
                        if (method.getName().equals("getWriter")) return new PrintWriter(body);
                        return null;
                    });
            filter.doFilterInternal(request,response,(req,res) -> fail("依赖失败后不得继续请求"));
            assertEquals(503,status[0]);
            assertFalse(body.toString().contains("secret"));
            assertNull(UserContext.getUserId());
            assertNull(SecurityContextHolder.getContext().getAuthentication());
        }
    }
}
