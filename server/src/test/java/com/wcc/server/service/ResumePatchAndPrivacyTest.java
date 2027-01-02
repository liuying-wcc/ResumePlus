package com.wcc.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.pojo.enums.ModuleTypeEnum;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResumePatchAndPrivacyTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private ObjectNode sampleRouteBDoc() throws Exception {
        return (ObjectNode) JSON.readTree("""
                {
                  "content": [
                    {
                      "id": "1",
                      "moduleType": 1,
                      "sortOrder": 0,
                      "moduleData": {
                        "name": "张三",
                        "city": "上海",
                        "phone": "13800138000",
                        "email": "test@example.com",
                        "photoUrl": "",
                        "headerHidden": false,
                        "intent": {"position": "Java 工程师", "city": "上海", "salary": "", "status": ""},
                        "presentation": {}
                      }
                    },
                    {
                      "id": "2",
                      "moduleType": 9,
                      "sortOrder": 10,
                      "moduleData": {"items": [{"id": "item-sum1", "content": "<p>原个人总结</p>"}]}
                    },
                    {
                      "id": "3",
                      "moduleType": 2,
                      "sortOrder": 20,
                      "moduleData": {
                        "items": [{
                          "company": "星辰科技",
                          "role": "后端工程师",
                          "department": "基础架构部",
                          "startDate": "2023.06",
                          "endDate": "",
                          "isCurrent": true,
                          "techStack": ["Java", "Spring Boot"],
                          "bullets": [{"id": "item-b1", "content": "<p>负责订单系统，联系 owner@corp.com</p>"}]
                        }]
                      }
                    },
                    {
                      "id": "4",
                      "moduleType": 4,
                      "sortOrder": 30,
                      "moduleData": {
                        "items": [{
                          "name": "分布式网关",
                          "role": "核心开发",
                          "startDate": "2024.01",
                          "endDate": "2024.12",
                          "isCurrent": false,
                          "link": "https://github.com/demo/gateway",
                          "techStack": ["Netty", "Redis"],
                          "description": "高并发网关，文档在 https://internal.corp/doc",
                          "highlights": [{"id": "item-h1", "content": "<p>峰值 QPS 5万</p>"}]
                        }]
                      }
                    },
                    {
                      "id": "5",
                      "moduleType": 11,
                      "sortOrder": 40,
                      "moduleData": {
                        "items": [{
                          "projectName": "Spring Cloud",
                          "date": "2024.08",
                          "projectUrl": "https://github.com/spring-cloud/spring-cloud-gateway",
                          "contributionUrl": "https://github.com/spring-cloud/spring-cloud-gateway/pull/123",
                          "description": "<p>修复路由刷新竞态问题</p>"
                        }]
                      }
                    }
                  ]
                }
                """);
    }

    @Test
    void visibleSectionsExemptsThreePublicUrlsAndMasksProseSecrets() throws Exception {
        ObjectNode doc = sampleRouteBDoc();
        List<Map<String, Object>> sections = ResumeReadService.visibleSections(doc);
        String serialized = JSON.writeValueAsString(sections);

        // 个人信息绝对不外泄
        assertFalse(serialized.contains("13800138000"));
        assertFalse(serialized.contains("test@example.com"));
        assertFalse(serialized.contains("owner@corp.com"));
        // 自由文本中的零散链接仍脱敏
        assertFalse(serialized.contains("https://internal.corp/doc"));
        // 3 个结构化公开链接完整放行
        assertTrue(serialized.contains("https://github.com/demo/gateway"));
        assertTrue(serialized.contains("https://github.com/spring-cloud/spring-cloud-gateway"));
        assertTrue(serialized.contains("https://github.com/spring-cloud/spring-cloud-gateway/pull/123"));
    }

    @Test
    void patchSupportsRouteBModulesAndPreservesProtectedValuesAndIds() throws Exception {
        ObjectNode doc = sampleRouteBDoc();
        ResumePatch patch = JSON.readValue("""
                {
                  "deleted": [],
                  "sections": [
                    {"id": "1", "type": "BASIC", "fields": {"position": "高级 Java 后端工程师"}, "entries": null},
                    {"id": "3", "type": "WORK", "fields": {}, "entries": [
                      {
                        "source": 1,
                        "fields": {
                          "techStack": ["Java", "Spring Boot", "Kafka"],
                          "bullets": [
                            {"id": "item-b1", "content": "<p>主导高并发订单链路重构，对接 [已隐藏]</p>"},
                            {"content": "<p>核心接口 P99 降低 45%</p>"}
                          ]
                        }
                      }
                    ]},
                    {"id": "4", "type": "PROJECT", "fields": {}, "entries": [
                      {
                        "source": 1,
                        "fields": {
                          "link": "https://github.com/demo/gateway-v2",
                          "description": "高并发网关升级版，详见 [已隐藏]",
                          "highlights": ["<p>峰值 QPS 提升至 10 万</p>"]
                        }
                      }
                    ]},
                    {"id": "5", "type": "OPENSOURCE", "fields": {}, "entries": [
                      {
                        "source": 1,
                        "fields": {
                          "projectUrl": "https://github.com/spring-cloud/spring-cloud-gateway",
                          "contributionUrl": "https://github.com/spring-cloud/spring-cloud-gateway/pull/456",
                          "description": "<p>修复动态路由刷新竞态并补充单测</p>"
                        }
                      }
                    ]},
                    {"id": "2", "type": "SUMMARY", "fields": {}, "entries": [
                      {"source": 1, "fields": {"content": "<p>5 年高并发 Java 后端研发经验</p>"}}
                    ]},
                    {"id": null, "type": "CUSTOM", "fields": {"title": "技术分享", "content": "<p>内部分享 Netty 内存管理</p>"}, "entries": null}
                  ]
                }
                """, ResumePatch.class);

        ObjectNode edited = doc.deepCopy();
        patch.apply(edited);
        List<ResumeChange> changes = ResumeChange.diff(doc, edited);

        // 验证生成 UPDATE(BASIC/WORK/PROJECT/OPENSOURCE/SUMMARY) + ADD(CUSTOM) + REORDER
        assertTrue(changes.stream().anyMatch(c -> "UPDATE".equals(c.operation()) && "1".equals(c.contentId())));
        assertTrue(changes.stream().anyMatch(c -> "UPDATE".equals(c.operation()) && "3".equals(c.contentId())));
        assertTrue(changes.stream().anyMatch(c -> "ADD".equals(c.operation()) && Integer.valueOf(ModuleTypeEnum.CUSTOM.getCode()).equals(c.moduleType())));
        assertTrue(changes.stream().anyMatch(c -> "REORDER".equals(c.operation())));

        // 脱敏邮箱与自由文本链接已无损还原，且新 bullet 自动分配了 item-xxx ID
        JsonNode workRow = edited.path("content").get(1);
        assertEquals("item-b1", workRow.at("/moduleData/items/0/bullets/0/id").asText());
        assertEquals("<p>主导高并发订单链路重构，对接 owner@corp.com</p>",
                workRow.at("/moduleData/items/0/bullets/0/content").asText());
        assertTrue(workRow.at("/moduleData/items/0/bullets/1/id").asText().startsWith("item-"));

        JsonNode projRow = edited.path("content").get(2);
        assertEquals("https://github.com/demo/gateway-v2", projRow.at("/moduleData/items/0/link").asText());
        assertEquals("高并发网关升级版，详见 https://internal.corp/doc",
                projRow.at("/moduleData/items/0/description").asText());
        assertEquals("item-h1", projRow.at("/moduleData/items/0/highlights/0/id").asText());
    }

    @Test
    void patchRejectsDeletingBuiltinSectionAndInvalidUrls() throws Exception {
        ObjectNode doc = sampleRouteBDoc();
        ResumePatch deleteBuiltin = JSON.readValue("""
                {
                  "deleted": ["2"],
                  "sections": [
                    {"id": "1", "type": "BASIC", "fields": {}, "entries": null},
                    {"id": "3", "type": "WORK", "fields": {}, "entries": [{"source": 1, "fields": {}}]},
                    {"id": "4", "type": "PROJECT", "fields": {}, "entries": [{"source": 1, "fields": {}}]},
                    {"id": "5", "type": "OPENSOURCE", "fields": {}, "entries": [{"source": 1, "fields": {}}]}
                  ]
                }
                """, ResumePatch.class);
        ResumePatch.Correction ex1 = assertThrows(ResumePatch.Correction.class, () -> deleteBuiltin.apply(doc.deepCopy()));
        assertEquals("BUILTIN_SECTION_IMMUTABLE", ex1.reason);

        ResumePatch badUrl = JSON.readValue("""
                {
                  "deleted": [],
                  "sections": [
                    {"id": "1", "type": "BASIC", "fields": {}, "entries": null},
                    {"id": "2", "type": "SUMMARY", "fields": {}, "entries": [{"source": 1, "fields": {}}]},
                    {"id": "3", "type": "WORK", "fields": {}, "entries": [{"source": 1, "fields": {}}]},
                    {"id": "4", "type": "PROJECT", "fields": {}, "entries": [
                      {"source": 1, "fields": {"link": "https://user:secret@github.com/demo/repo"}}
                    ]},
                    {"id": "5", "type": "OPENSOURCE", "fields": {}, "entries": [{"source": 1, "fields": {}}]}
                  ]
                }
                """, ResumePatch.class);
        ResumePatch.Correction ex2 = assertThrows(ResumePatch.Correction.class, () -> badUrl.apply(doc.deepCopy()));
        assertEquals("INVALID_URL", ex2.reason);

        ResumePatch xss = JSON.readValue("""
                {
                  "deleted": [],
                  "sections": [
                    {"id": "1", "type": "BASIC", "fields": {}, "entries": null},
                    {"id": "2", "type": "SUMMARY", "fields": {}, "entries": [
                      {"source": 1, "fields": {"content": "<script>alert(1)</script>"}}
                    ]},
                    {"id": "3", "type": "WORK", "fields": {}, "entries": [{"source": 1, "fields": {}}]},
                    {"id": "4", "type": "PROJECT", "fields": {}, "entries": [{"source": 1, "fields": {}}]},
                    {"id": "5", "type": "OPENSOURCE", "fields": {}, "entries": [{"source": 1, "fields": {}}]}
                  ]
                }
                """, ResumePatch.class);
        ResumePatch.Correction ex3 = assertThrows(ResumePatch.Correction.class, () -> xss.apply(doc.deepCopy()));
        assertEquals("INVALID_MARKUP", ex3.reason);
    }
}
