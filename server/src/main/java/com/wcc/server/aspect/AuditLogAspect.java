package com.wcc.server.aspect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.common.context.UserContext;
import com.wcc.pojo.entity.SysOperLog;
import com.wcc.server.annotation.AuditLog;
import com.wcc.server.repository.SysOperLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作审计切面：方法成功后写入审计日志
 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditLogAspect {

    private static final List<String> SENSITIVE_FIELDS = List.of(
            "password", "confirmPassword", "oldPassword", "newPassword", "captchaCode", "refreshToken");

    private final SysOperLogRepository sysOperLogRepository;
    private final ObjectMapper objectMapper;

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint pjp, AuditLog auditLog) throws Throwable {
        Object result = pjp.proceed();
        try {
            saveLog(auditLog.value(), pjp.getArgs());
        } catch (Exception e) {
            log.warn("审计日志写入失败: {}", e.getMessage());
        }
        return result;
    }

    private void saveLog(String operation, Object[] args) {
        String detail = buildDetail(args);
        Long userId = UserContext.getUserId();
        SysOperLog entry = SysOperLog.builder()
                .userId(userId)
                .operation(operation)
                .detail(detail)
                .ip(getClientIp())
                .createTime(LocalDateTime.now())
                .build();
        sysOperLogRepository.save(entry);
    }

    private String buildDetail(Object[] args) {
        if (args == null || args.length == 0) {
            return "";
        }
        try {
            JsonNode detail = objectMapper.valueToTree(args[0]);
            removeSensitiveFields(detail);
            String json = objectMapper.writeValueAsString(detail);
            return json.length() > 400 ? json.substring(0, 400) : json;
        } catch (Exception e) {
            // 序列化失败时不回退到 DTO.toString()，避免敏感字段进入日志。
            return "";
        }
    }

    private void removeSensitiveFields(JsonNode node) {
        if (node instanceof ObjectNode objectNode) {
            objectNode.remove(SENSITIVE_FIELDS);
        }
        if (node != null && node.isContainerNode()) {
            node.forEach(this::removeSensitiveFields);
        }
    }

    private String getClientIp() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return "unknown";
        }
        HttpServletRequest request = attrs.getRequest();
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            return request.getRemoteAddr();
        }
        return ip.contains(",") ? ip.split(",")[0].trim() : ip;
    }
}
