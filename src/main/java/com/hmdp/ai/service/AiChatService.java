package com.hmdp.ai.service;

import cn.hutool.crypto.digest.DigestUtil;
import com.hmdp.ai.client.VertexChatClient;
import com.hmdp.ai.config.VertexAiConfig;
import com.hmdp.ai.dto.ChatReply;
import com.hmdp.ai.memory.ChatHistoryStore;
import com.hmdp.ai.support.AiContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AI 对话服务：回答缓存 → 会话记忆 → Vertex AI（Tool Calling）。
 * <p>
 * 回答缓存策略：同一问题（归一化后）在 TTL 内命中直接返回缓存，不再调用大模型；
 * 但只要本次回答调用过任一业务工具（结果可能随库存/数据变化），就不写入缓存。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatService {

    private static final String ANSWER_CACHE_PREFIX = "HMDP:AI:ANSWER:";

    private final VertexChatClient vertexChatClient;
    private final ChatHistoryStore chatHistoryStore;
    private final StringRedisTemplate stringRedisTemplate;

    @Value("${hmdp.ai.chat.answer-cache-ttl-minutes:30}")
    private long cacheTtlMinutes;

    @Value("${hmdp.ai.chat.memory-max-messages:20}")
    private int maxTurns;

    public ChatReply chat(String sessionId, String message, Long userId) {
        String sid = StringUtils.hasText(sessionId) ? sessionId : UUID.randomUUID().toString();
        String cacheKey = ANSWER_CACHE_PREFIX + DigestUtil.md5Hex(normalize(message));

        String cached = getCache(cacheKey);
        if (cached != null) {
            log.debug("回答缓存命中: session={}, key={}", sid, cacheKey);
            return new ChatReply(sid, cached, true);
        }

        AiContext.init(userId);
        try {
            List<Map<String, String>> history = chatHistoryStore.load(sid, maxTurns);
            VertexChatClient.ChatCompletion completion =
                    vertexChatClient.chat(VertexAiConfig.SYSTEM_PROMPT, history, message);
            String reply = completion.content();
            chatHistoryStore.append(sid, message, reply, maxTurns);
            if (!completion.toolInvoked() && !AiContext.isToolInvoked()) {
                putCache(cacheKey, reply);
            }
            return new ChatReply(sid, reply, false);
        } finally {
            AiContext.clear();
        }
    }

    /** 归一化：去首尾空白、压缩连续空白、转小写 */
    private String normalize(String message) {
        return message == null ? "" : message.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    private String getCache(String key) {
        try {
            return stringRedisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("读取回答缓存失败（Redis 不可用？）: {}", e.getMessage());
            return null;
        }
    }

    private void putCache(String key, String reply) {
        if (!StringUtils.hasText(reply)) {
            return;
        }
        try {
            stringRedisTemplate.opsForValue().set(key, reply, Duration.ofMinutes(cacheTtlMinutes));
        } catch (Exception e) {
            log.warn("写入回答缓存失败（Redis 不可用？）: {}", e.getMessage());
        }
    }
}
