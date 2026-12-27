package com.wcc.server.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.common.result.ErrorCode;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * JWT 认证过滤器：从请求头提取并解析 Token，检查 Redis 黑名单，设置 SecurityContext。
 * 继承 OncePerRequestFilter 确保每个请求只执行一次。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtils jwtUtils;
    private final TokenBlacklistService tokenBlacklistService;
    private final ObjectMapper objectMapper;
    private final com.wcc.server.service.CliCredentials cli;
    private final com.wcc.server.mapper.SysUserMapper users;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        // 只处理需要认证的路径（匹配 SecurityConfig 中非 permitAll 的路径）
        String token = extractTokenFromRequest(request);

        if (request.getServletPath() != null && request.getServletPath().startsWith("/cli/")) {
            Long owner = cli.owner(token);
            if (owner != null) {
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                        owner, null, List.of(new SimpleGrantedAuthority("CLI_READ"))));
                UserContext.setUserId(owner);
            }
        } else if (StringUtils.hasText(token) && jwtUtils.validateToken(token)) {
            try {
                // 1. 拒绝 Refresh Token 充当 Access Token（typ=refresh 只能作为 /auth/refresh 的请求体凭证）
                if (jwtUtils.isRefreshToken(token)) {
                    log.warn("Refresh Token 被用于普通请求，已拒绝: refreshTokenId={}", jwtUtils.getTokenId(token));
                    SecurityContextHolder.clearContext();
                } else {
                    String accessTokenId = jwtUtils.getTokenId(token);
                    boolean blacklisted = tokenBlacklistService.isBlacklisted(accessTokenId);

                    // 2. 黑名单拦截（仅受保护路径）。/auth/** 认证接口各自校验请求体里的凭证
                    //    （refresh 校验 Refresh Token），不能因请求头携带已拉黑的旧 Access Token 而 401，
                    //    否则登出/改密后 refresh 与 logout 接口本身不可达。
                    if (blacklisted && !request.getRequestURI().startsWith("/auth/")) {
                        log.warn("Token 已被加入黑名单, accessTokenId={}", accessTokenId);
                        writeUnauthorized(response, "Token 已失效，请重新登录");
                        return;
                    }

                    if (!blacklisted) {
                        // 3. 有效 token：解析用户信息
                        Long userId = jwtUtils.getUserIdFromToken(token);
                        String role = jwtUtils.getRoleFromToken(token);

                        var owner = users.selectById(userId);
                        if (!"OWNER".equals(role) || owner == null || !owner.isLocalOwner()) {
                            writeUnauthorized(response, "请使用本机所有者登录");
                            return;
                        }

                        // 4. 设置 Spring Security 上下文
                        SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + role);
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(userId, null, List.of(authority));
                        SecurityContextHolder.getContext().setAuthentication(authentication);

                        // 5. 设置 UserContext（ThreadLocal 传递 userId）
                        UserContext.setUserId(userId);
                    }
                    // 黑名单 token 访问 /auth/**：按匿名放行（token 已注销，不设置认证上下文）
                }

            } catch (DataAccessResourceFailureException e) {
                log.error("认证依赖服务不可用", e);
                SecurityContextHolder.clearContext();
                UserContext.remove();
                writeFailure(response, ErrorCode.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE.getMessage());
                return;
            } catch (QueryTimeoutException e) {
                log.error("认证依赖服务超时", e);
                SecurityContextHolder.clearContext();
                UserContext.remove();
                writeFailure(response, ErrorCode.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE.getMessage());
                return;
            } catch (Exception e) {
                log.warn("JWT 解析失败: {}", e.getMessage());
                SecurityContextHolder.clearContext();
            }
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            // 请求结束，清理 ThreadLocal（避免内存泄漏）
            UserContext.remove();
        }
    }

    /**
     * 从请求头中提取 JWT Token（格式: "Bearer xxx"）
     */
    private String extractTokenFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }

    /**
     * 直接输出 401 JSON（用于黑名单拦截，不走 ExceptionHandler）
     */
    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        writeFailure(response, ErrorCode.UNAUTHENTICATED, message);
    }

    private void writeFailure(HttpServletResponse response, ErrorCode code, String message) throws IOException {
        response.setStatus(code.getHttpStatus());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        Result<?> result = Result.fail(code.getCode(), message);
        response.getWriter().write(objectMapper.writeValueAsString(result));
    }
}
