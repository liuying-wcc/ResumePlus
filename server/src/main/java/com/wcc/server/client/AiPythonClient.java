package com.wcc.server.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.AiChatStreamDTO;
import com.wcc.pojo.dto.AiRecommendInternalDTO;
import com.wcc.pojo.vo.*;
import com.wcc.server.config.properties.AiServiceProperties;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.io.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class AiPythonClient {
    private final HttpClient aiHttpClient;
    private final ObjectMapper json;
    private final AiServiceProperties config;

    private InputStream request(String path, Object body, boolean stream) {
        return request(path, body, stream, null);
    }

    private InputStream request(String path, Object body, boolean stream, java.time.Duration timeoutOverride) {
        try {
            var timeout = timeoutOverride != null
                    ? timeoutOverride
                    : (stream ? config.getStreamTimeout() : config.getReadTimeout());
            var builder = HttpRequest.newBuilder(URI.create(config.getBaseUrl() + path))
                    .timeout(timeout)
                    .header("X-AI-Service-Token", config.getInternalToken());
            if (body != null) builder.header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)));
            var response = aiHttpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() == 200) {
                if (body instanceof AiChatStreamDTO chat)
                    log.info("AI upstream connected requestId={} protocol={}", chat.requestId(), response.version());
                else if (body instanceof AiRecommendInternalDTO rec)
                    log.info("AI recommend connected requestId={} module={} protocol={}",
                            rec.requestId(), rec.moduleType(), response.version());
                return response.body();
            }
            int status = response.statusCode();
            log.warn("AI internal request rejected status={}", status);
            try (var in = response.body()) {
                var error = json.readTree(in.readNBytes(8192));
                throw AiServiceException.from(status, error.path("code").asText(""));
            } catch (IOException malformed) {
                // 网关可能返回 HTML 或截断的响应，仍保留已知 HTTP 状态。
                throw AiServiceException.from(status, "");
            }
        } catch (HttpTimeoutException ex) {
            throw AiServiceException.from(504, "AI_TIMEOUT");
        } catch (IOException | InterruptedException ex) {
            log.warn("AI internal request failed path={} type={}", path, ex.getClass().getSimpleName());
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new BaseException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    public List<AiModelVO> models(Long userId) {
        String path = userId == null ? "/internal/ai/models" : "/internal/ai/models?userId=" + userId;
        try (var in = request(path, null, false)) {
            return Arrays.asList(json.treeToValue(json.readTree(in).required("models"), AiModelVO[].class));
        } catch (IOException e) {
            throw new BaseException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    /** 探测 Python 端内置供应商的环境变量密钥状态；AI 服务未启动时静默返回空，不阻塞设置页。 */
    public Optional<Map<String, Boolean>> envStatus() {
        try (var in = request("/internal/ai/models/env-status", null, false, java.time.Duration.ofSeconds(2))) {
            var root = json.readTree(in).path("providers");
            Map<String, Boolean> status = new LinkedHashMap<>();
            var fields = root.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                status.put(entry.getKey(), entry.getValue().asBoolean(false));
            }
            return Optional.of(status);
        } catch (Exception ex) {
            log.debug("AI env-status probe skipped type={}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** 发起单模型轻量连接测试（不落库 ai_run / ai_model_call）。 */
    public com.fasterxml.jackson.databind.JsonNode testModel(Map<String, Object> body) {
        try (var in = request("/internal/ai/models/test", body, false, java.time.Duration.ofSeconds(25))) {
            return json.readTree(in);
        } catch (IOException e) {
            throw new BaseException(ErrorCode.SERVICE_UNAVAILABLE, "AI 服务暂不可用，请确认 ResumePlusAI 服务已启动");
        }
    }

    public com.fasterxml.jackson.databind.JsonNode conversations(Object body) {
        try (var in = request("/internal/ai/conversations", body, false)) {
            return json.readTree(in);
        } catch (IOException e) {
            throw new BaseException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    public InputStream stream(AiChatStreamDTO dto) {
        return request("/internal/ai/chat/stream", dto, true);
    }

    public InputStream resume(Long uid, String id, Long resumeId, Long conversationId, int offset, int thinkingOffset) {
        return request("/internal/ai/chat/" + id + "/stream?userId=" + uid + "&resumeId=" + resumeId
                + "&conversationId=" + conversationId + "&offset=" + offset + "&thinkingOffset=" + thinkingOffset, null, true);
    }

    public AiChatStopVO stop(String id, Long uid) {
        try (var in = request("/internal/ai/chat/" + id + "/stop", Map.of("userId", uid.toString()), false)) {
            return json.readValue(in, AiChatStopVO.class);
        } catch (IOException e) {
            throw new BaseException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    /** 发起新建简历「AI 分步推荐」单步生成 SSE 流（Java 已完成岗位去备注与素材脱敏）。 */
    public InputStream recommendStep(AiRecommendInternalDTO dto) {
        return request("/internal/ai/recommend/step", dto, true);
    }

    /** 停止正在进行的分步推荐单步生成任务。 */
    public AiChatStopVO stopRecommend(String id, Long uid) {
        try (var in = request("/internal/ai/recommend/" + id + "/stop", Map.of("userId", uid.toString()), false)) {
            return json.readValue(in, AiChatStopVO.class);
        } catch (IOException e) {
            throw new BaseException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }
}
