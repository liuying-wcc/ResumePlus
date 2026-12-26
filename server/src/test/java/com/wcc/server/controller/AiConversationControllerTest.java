package com.wcc.server.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AiConversationControllerTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void historyPreservesToolReasonsAndOrderAfterRefresh() throws Exception {
        var page = json.readTree("""
                {"items":[{"id":"42","role":"assistant","status":"complete","tools":[
                  {"toolCallId":"a","order":1,"callNo":1,"status":"SUCCEEDED","sections":2},
                  {"toolCallId":"b","order":2,"callNo":1,"status":"FAILED","reason":"DUPLICATE_REQUEST"},
                  {"toolCallId":"c","order":3,"callNo":2,"status":"FAILED","reason":"INVALID_ARGUMENT"}
                ]}]}
                """);
        var controller = new AiConversationController(
                (action, resumeId, id, title, model, before) -> page, json);
        var response = json.valueToTree(controller.messages(1L, 2L, null));
        var tools = response.at("/data/items/0/tools");
        assertEquals(3, tools.size());
        assertEquals(2, tools.at("/0/sections").asInt());
        assertTrue(tools.at("/0/reason").isNull() || tools.at("/0/reason").isMissingNode());
        assertEquals("b", tools.at("/1/toolCallId").asText());
        assertEquals(2, tools.at("/1/order").asInt());
        assertEquals("DUPLICATE_REQUEST", tools.at("/1/reason").asText());
        assertEquals("INVALID_ARGUMENT", tools.at("/2/reason").asText());
    }

    @Test
    void historyPreservesReferenceLabelsAfterRefresh() throws Exception {
        var page = json.readTree("""
                {"items":[{"role":"user","text":"再精简","references":["简历正文 · 项目经历","AI 建议 · 项目经历"]}]}
                """);
        var controller = new AiConversationController(
                (action, resumeId, id, title, model, before) -> page, json);
        var response = json.valueToTree(controller.messages(1L, 2L, null));
        assertEquals(page.at("/items/0/references"), response.at("/data/items/0/references"));
    }

    @Test
    void detailPreservesNextTurnEstimateAndCapacityDecision() throws Exception {
        var detail = json.readTree("""
                {"usage":{"model":"DEMO","tokens":660,"limit":1000,"estimated":true,"allowed":false}}
                """);
        var controller = new AiConversationController(
                (action, resumeId, id, title, model, before) -> detail, json);
        var usage = controller.detail(1L, 2L, "DEMO").getData().usage();
        assertEquals(660, usage.tokens());
        assertEquals(1000, usage.limit());
        assertTrue(usage.estimated());
        assertFalse(usage.allowed());
    }
}
