package com.wcc.server.sse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@RequiredArgsConstructor
public class AiSseRelay {
    private static final java.util.Set<String> EVENTS = java.util.Set.of(
            "start", "ready", "stage", "tool_start", "tool_end", "tool_error", "tool_cancelled",
            "thinking_start", "thinking_delta", "thinking_end", "text", "result", "done", "error");
    private final ObjectMapper json;

    public void relay(AiStreamContext ctx, InputStream stream) throws IOException {
        ctx.attach(stream);
        var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        String event = "";
        StringBuilder data = new StringBuilder();
        String line;
        while (!ctx.finished.get() && (line = reader.readLine()) != null) {
            if (line.startsWith(":")) ctx.emitter.send(SseEmitter.event().comment("keepalive"));
            else if (line.startsWith("event:")) event = line.substring(6).trim();
            else if (line.startsWith("data:")) data.append(line.substring(5)).append('\n');
            else if (line.isEmpty() && !data.isEmpty()) {
                if (!EVENTS.contains(event)) throw new IOException("Unexpected AI stream event");
                ObjectNode body = (ObjectNode) json.readTree(data.toString());
                boolean end = event.equals("done") || event.equals("error");
                ctx.emitter.send(SseEmitter.event().name(event).data(body, org.springframework.http.MediaType.APPLICATION_JSON));
                if (end) {
                    ctx.finished.set(true);
                    return;
                }
                data.setLength(0);
                event = "";
            }
        }
        if (!ctx.finished.get()) throw new EOFException();
    }
}
