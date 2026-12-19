package com.wcc.server.sse;

import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class AiStreamContext {
    public final Long userId;
    public final SseEmitter emitter;
    public final AtomicBoolean finished = new AtomicBoolean();
    private volatile InputStream upstream;

    public void attach(InputStream stream) throws IOException {
        upstream = stream;
        if (finished.get()) stream.close();
    }

    public void disconnect() {
        if (finished.compareAndSet(false, true) && upstream != null) {
            try { upstream.close(); } catch (IOException ignored) { }
        }
    }
}
