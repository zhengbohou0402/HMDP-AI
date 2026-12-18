package com.hmdp.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.ai.client.VertexChatClient;
import com.hmdp.ai.config.GoogleOAuthTokenProvider;
import com.hmdp.ai.config.VertexAiConfig;
import com.hmdp.ai.config.VertexAiProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.annotation.Tool;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Vertex AI 链路冒烟测试（真实调用，需本机 ADC 凭据与网络）。
 * <p>
 * 运行方式：RUN_VERTEX_IT=true mvn -Dtest=VertexSmokeTest test
 * 验证点：ADC 换 token → Vertex OpenAI 兼容端点 → gemini-4-hydrogen → Tool Calling 往返
 * （含 thought_signature 原样回传，否则第二轮请求会 400）。
 */
@EnabledIfEnvironmentVariable(named = "RUN_VERTEX_IT", matches = "true")
class VertexSmokeTest {

    static class DemoTools {
        final AtomicBoolean invoked = new AtomicBoolean(false);

        @Tool(description = "查询指定店铺的店名")
        public String queryShopName(long shopId) {
            invoked.set(true);
            return "{\"shopId\":" + shopId + ",\"name\":\"阿山炭火烤肉\",\"area\":\"天河区\"}";
        }
    }

    @Test
    void toolCallingRoundTrip() {
        VertexAiProperties props = new VertexAiProperties();
        ObjectMapper mapper = new ObjectMapper();
        VertexAiConfig config = new VertexAiConfig();
        GoogleOAuthTokenProvider tokenProvider = config.googleOAuthTokenProvider(props, mapper);

        DemoTools tools = new DemoTools();
        VertexChatClient client = new VertexChatClient(props, tokenProvider, mapper, ToolCallbacks.from(tools));

        VertexChatClient.ChatCompletion completion = client.chat(
                "你是店铺助手，必须调用工具查询店铺真实名称后再回答。",
                List.of(), "店铺 1 叫什么名字？");

        System.out.println("[VertexSmokeTest] reply = " + completion.content()
                + ", toolInvoked = " + completion.toolInvoked());
        assertTrue(completion.toolInvoked(), "模型应当调用 queryShopName 工具");
        assertTrue(tools.invoked.get(), "本地工具方法应被实际执行");
        assertTrue(completion.content().contains("阿山炭火烤肉"), "最终回答应包含工具返回的店名");
        assertFalse(completion.content().isBlank());
    }
}
