package com.hmdp.ai.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.ai.config.GoogleOAuthTokenProvider;
import com.hmdp.ai.config.VertexAiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Vertex AI（Gemini）OpenAI 兼容端点客户端 + 手写 Tool Calling 循环。
 * <p>
 * 为什么不用 Spring AI 的 OpenAiChatModel 直接跑工具调用：Gemini 在 OpenAI 兼容端点上返回工具调用时，
 * 会在 assistant 消息里带 {@code extra_content.google.thought_signature}，下一轮请求必须原样回传，
 * 否则 400 "Function call is missing a thought_signature"。Spring AI 1.0.9 的 OpenAI 客户端会丢弃该字段，
 * 因此这里用 RestClient + JsonNode 直接收发原始 JSON（保留 extra_content），
 * 只复用 Spring AI 的 @Tool 注解与 ToolCallback 抽象（工具定义、参数 schema、反射调用）。
 */
@Slf4j
public class VertexChatClient {

    /** 单次对话内最多的工具调用轮数，防止死循环 */
    private static final int MAX_TOOL_ROUNDS = 5;

    private final VertexAiProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final Map<String, ToolCallback> toolCallbacks = new LinkedHashMap<>();
    private final List<Map<String, Object>> toolDefinitions = new ArrayList<>();

    public VertexChatClient(VertexAiProperties properties,
                            GoogleOAuthTokenProvider tokenProvider,
                            ObjectMapper objectMapper,
                            ToolCallback... tools) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder()
                .baseUrl(properties.getOpenAiBaseUrl())
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().setBearerAuth(tokenProvider.getAccessToken());
                    return execution.execute(request, body);
                })
                .build();
        if (tools != null) {
            for (ToolCallback tool : tools) {
                register(tool);
            }
        }
    }

    /** 便捷工厂：从带 @Tool 注解的 bean 构建客户端（内部走 Spring AI ToolCallbacks.from） */
    public static VertexChatClient of(VertexAiProperties properties,
                                      GoogleOAuthTokenProvider tokenProvider,
                                      ObjectMapper objectMapper,
                                      Object... toolBeans) {
        return new VertexChatClient(properties, tokenProvider, objectMapper, ToolCallbacks.from(toolBeans));
    }

    private void register(ToolCallback callback) {
        ToolDefinition def = callback.getToolDefinition();
        toolCallbacks.put(def.name(), callback);
        try {
            Map<String, Object> parameters = objectMapper.readValue(def.inputSchema(),
                    new TypeReference<Map<String, Object>>() {
                    });
            Map<String, Object> function = new LinkedHashMap<>();
            function.put("name", def.name());
            function.put("description", def.description());
            function.put("parameters", parameters);
            Map<String, Object> tool = new LinkedHashMap<>();
            tool.put("type", "function");
            tool.put("function", function);
            toolDefinitions.add(tool);
        } catch (Exception e) {
            throw new IllegalStateException("解析工具 schema 失败: " + def.name(), e);
        }
    }

    /**
     * 执行一轮带工具调用的完整对话（内部自动完成多轮 tool 往返）。
     *
     * @param systemPrompt 系统提示词
     * @param history      历史消息 [{"role":"user|assistant","content":"..."}]
     * @param userMessage  本轮用户输入
     */
    public ChatCompletion chat(String systemPrompt, List<Map<String, String>> history, String userMessage) {
        List<Map<String, Object>> messages = new ArrayList<>();
        Map<String, Object> system = new LinkedHashMap<>();
        system.put("role", "system");
        system.put("content", systemPrompt);
        messages.add(system);
        if (history != null) {
            for (Map<String, String> turn : history) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("role", turn.get("role"));
                m.put("content", turn.get("content"));
                messages.add(m);
            }
        }
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("role", "user");
        user.put("content", userMessage);
        messages.add(user);

        boolean toolInvoked = false;
        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            JsonNode response = post(messages);
            JsonNode messageNode = response.path("choices").path(0).path("message");
            Map<String, Object> assistantMessage = objectMapper.convertValue(messageNode,
                    new TypeReference<Map<String, Object>>() {
                    });
            JsonNode toolCalls = messageNode.path("tool_calls");

            if (!toolCalls.isArray() || toolCalls.isEmpty()) {
                return new ChatCompletion(messageNode.path("content").asText(""), toolInvoked);
            }

            toolInvoked = true;
            // 关键：原样回传 assistant 消息（含 extra_content.google.thought_signature）
            messages.add(assistantMessage);

            for (JsonNode call : toolCalls) {
                String callId = call.path("id").asText();
                String name = call.path("function").path("name").asText();
                String arguments = call.path("function").path("arguments").asText("{}");
                if (arguments == null || arguments.isBlank()) {
                    arguments = "{}";
                }
                String result = invokeTool(name, arguments);
                Map<String, Object> toolMessage = new LinkedHashMap<>();
                toolMessage.put("role", "tool");
                toolMessage.put("tool_call_id", callId);
                toolMessage.put("content", result);
                messages.add(toolMessage);
                log.debug("工具调用: {}({}) -> {}", name, arguments,
                        result.length() > 200 ? result.substring(0, 200) + "..." : result);
            }
        }
        throw new IllegalStateException("工具调用轮数超过上限 " + MAX_TOOL_ROUNDS);
    }

    private String invokeTool(String name, String arguments) {
        ToolCallback callback = toolCallbacks.get(name);
        if (callback == null) {
            return "{\"error\":\"工具不存在: " + name + "\"}";
        }
        try {
            String result = callback.call(arguments);
            return result == null ? "null" : result;
        } catch (Exception e) {
            log.error("工具 {} 执行失败", name, e);
            return "{\"error\":\"" + e.getMessage().replace("\"", "'") + "\"}";
        }
    }

    private JsonNode post(List<Map<String, Object>> messages) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getModel());
        body.put("messages", messages);
        body.put("max_tokens", properties.getMaxTokens());
        body.put("temperature", properties.getTemperature());
        if (!toolDefinitions.isEmpty()) {
            body.put("tools", toolDefinitions);
        }
        try {
            String raw = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            return objectMapper.readTree(raw);
        } catch (Exception e) {
            throw new IllegalStateException("调用 Vertex AI 失败: " + e.getMessage(), e);
        }
    }

    /**
     * 对话结果
     *
     * @param content     最终回答文本
     * @param toolInvoked 本次回答是否调用过业务工具
     */
    public record ChatCompletion(String content, boolean toolInvoked) {
    }
}
