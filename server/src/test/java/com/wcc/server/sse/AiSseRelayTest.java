package com.wcc.server.sse;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AiSseRelayTest {
    private final AiSseRelay relay = new AiSseRelay(new ObjectMapper());
    private final List<Frame> events = new ArrayList<>();
    private final AiStreamContext ctx = new AiStreamContext(1L, new SseEmitter() {
        @Override
        public void send(SseEventBuilder event) {
            String name = null;
            for (var part : event.build()) {
                if (part.getData() instanceof String text && text.startsWith("event:")) {
                    name = text.lines().findFirst().orElseThrow().substring(6).trim();
                } else if (part.getData() instanceof JsonNode data) {
                    assertEquals(MediaType.APPLICATION_JSON, part.getMediaType());
                    events.add(new Frame(name, data));
                }
            }
        }
    });

    private record Frame(String name, JsonNode data) {}

    private void forward(String stream) throws IOException {
        relay.relay(ctx, new ByteArrayInputStream(stream.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void preservesToolIdentityAndCompletionOrderThroughCorrectionAndPublication() throws IOException {
        forward("""
                event: tool_start
                data: {"callNo":1,"toolCallId":"a","order":1,"status":"RUNNING"}

                event: tool_start
                data: {"callNo":1,"toolCallId":"b","order":2,"status":"RUNNING"}

                event: tool_error
                data: {"callNo":1,"toolCallId":"b","order":2,"status":"FAILED","reason":"INVALID_TARGET"}

                event: tool_end
                data: {"callNo":1,"toolCallId":"a","order":1,"status":"SUCCEEDED","sections":1}

                event: tool_start
                data: {"callNo":2,"toolCallId":"c","order":3,"status":"RUNNING"}

                event: tool_end
                data: {"callNo":2,"toolCallId":"c","order":3,"status":"SUCCEEDED"}

                event: done
                data: {"assistantMessageId":"42",
                data: "estimated":true,"contextTokens":120,"contextLimit":8192,"usage":{"totalTokens":560}}

                """);

        assertTrue(ctx.finished.get());
        assertEquals(List.of("tool_start", "tool_start", "tool_error", "tool_end", "tool_start",
                "tool_end", "done"), events.stream().map(Frame::name).toList());
        var tools = events.subList(0, 6);
        assertEquals(List.of("a", "b", "b", "a", "c", "c"),
                tools.stream().map(f -> f.data.path("toolCallId").asText()).toList());
        assertEquals(List.of(1, 2, 2, 1, 3, 3),
                tools.stream().map(f -> f.data.path("order").asInt()).toList());
        assertEquals("INVALID_TARGET", events.get(2).data.path("reason").asText());
        assertEquals(2, events.get(5).data.path("callNo").asInt());
        var done = events.get(6).data;
        assertTrue(done.path("estimated").asBoolean());
        assertEquals(120, done.path("contextTokens").asInt());
        assertEquals(8192, done.path("contextLimit").asInt());
        assertEquals(560, done.at("/usage/totalTokens").asInt());
    }

    @Test
    void terminalErrorStopsRelayWithoutTriggeringTransportRecovery() throws IOException {
        forward("""
                event: tool_cancelled
                data: {"toolCallId":"a","order":1,"status":"CANCELLED"}

                event: error
                data: {"code":"CANCELLED","message":"生成已停止","assistantMessageId":"42"}

                event: done
                data: {"assistantMessageId":"42"}

                """);
        assertTrue(ctx.finished.get());
        assertEquals(List.of("tool_cancelled", "error"), events.stream().map(Frame::name).toList());
        assertEquals("CANCELLED", events.get(1).data.path("code").asText());
        assertEquals("生成已停止", events.get(1).data.path("message").asText());
    }

    @Test
    void truncatedStreamRetainsOnlyCompleteFramesAndAllowsRecovery() {
        assertThrows(EOFException.class, () -> forward("""
                event: text
                data: {"messageId":"42","callNo":2,"offset":7,"delta":"答💡案"}

                event: done
                data: {"assistantMessageId":"42"}
                """));
        assertFalse(ctx.finished.get());
        assertEquals(1, events.size());
        assertEquals("text", events.get(0).name);
        assertEquals(7, events.get(0).data.path("offset").asInt());
        assertEquals("答💡案", events.get(0).data.path("delta").asText());
    }
}
