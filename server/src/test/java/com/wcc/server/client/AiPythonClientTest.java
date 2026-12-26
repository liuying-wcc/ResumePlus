package com.wcc.server.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.wcc.server.config.properties.AiServiceProperties;
import com.wcc.server.handler.GlobalExceptionHandler;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AiPythonClientTest {
    @ParameterizedTest
    @CsvSource({
            "403,FORBIDDEN,403", "404,NOT_FOUND,404", "409,BUSY,4090",
            "409,ID_CONFLICT,4090", "409,CALL_CONFLICT,4090", "409,CANCELLED,4090",
            "410,EXPIRED,410", "422,INVALID_ARGUMENT,422", "422,CONTEXT_LIMIT,422",
            "422,UNPROCESSABLE_ENTITY,422", "429,MODEL_RATE_LIMIT,4029",
            "500,INTERNAL_ERROR,500", "502,MODEL_AUTH_FAILED,502", "503,DATABASE_ERROR,503",
            "504,CHAT_TIMEOUT,504", "504,MODEL_TIMEOUT,504"
    })
    void mapsPythonErrors(int status, String code, int numericCode) throws Exception {
        var error = request(status, "{\"code\":\"" + code + "\",\"message\":\"private\"}");
        var response = new GlobalExceptionHandler().handleAiException(error);
        assertEquals(status, response.getStatusCode().value());
        assertEquals(numericCode, response.getBody().getCode());
        assertEquals(Map.of("aiCode", code), response.getBody().getData());
        assertFalse(response.getBody().getMessage().contains("private"));
    }

    @ParameterizedTest
    @CsvSource({"404,''", "502,<html>private</html>"})
    void retainsStatusWithoutJson(int status, String body) throws Exception {
        var error = request(status, body);
        assertEquals(status, error.getErrorCode().getHttpStatus());
        assertFalse(error.getMessage().contains("private"));
    }

    private AiServiceException request(int status, String body) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/ai/models", exchange -> {
            try (exchange) {
                var bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var config = new AiServiceProperties();
            config.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
            config.setInternalToken("test");
            config.setReadTimeout(Duration.ofSeconds(3));
            var client = new AiPythonClient(HttpClient.newHttpClient(), new ObjectMapper(), config);
            return assertThrows(AiServiceException.class, client::models);
        } finally {
            server.stop(0);
        }
    }
}
