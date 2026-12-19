package com.wcc.server.security;

import com.wcc.server.config.properties.AiServiceProperties;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import java.security.MessageDigest;
import static java.nio.charset.StandardCharsets.UTF_8;
import lombok.RequiredArgsConstructor;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@RequiredArgsConstructor
public class InternalServiceAuthFilter extends OncePerRequestFilter {
    private final AiServiceProperties properties;

    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        if (req.getServletPath().startsWith("/internal/ai/")) {
            String secret = properties.getInternalToken();
            String supplied = req.getHeader("X-AI-Service-Token");
            if (secret == null || secret.isBlank() || supplied == null
                    || !MessageDigest.isEqual(secret.getBytes(UTF_8), supplied.getBytes(UTF_8))) {
                res.setStatus(403);
                return;
            }
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "resumeplus-ai", null, List.of(new SimpleGrantedAuthority("AI_INTERNAL"))));
        }
        chain.doFilter(req, res);
    }
}
