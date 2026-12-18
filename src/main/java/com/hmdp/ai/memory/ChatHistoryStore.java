package com.hmdp.ai.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 会话记忆（Redis）：复用点评项目已有 Redis 存多轮对话历史。
 * <p>
 * 结构：key = {@code HMDP:AI:CHAT:<sessionId>}，value = Redis List，每个元素是一轮 {"role","content"} JSON；
 * 每次写入刷新 7 天 TTL；最多保留 maxTurns 轮（user + assistant 各算一条）。Redis 不可用时优雅降级。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatHistoryStore {

    public static final String KEY_PREFIX = "HMDP:AI:CHAT:";
    private static final long TTL_DAYS = 7L;

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    public List<Map<String, String>> load(String sessionId, int maxTurns) {
        try {
            List<String> jsons = stringRedisTemplate.opsForList().range(key(sessionId), 0, -1);
            if (jsons == null || jsons.isEmpty()) {
                return new ArrayList<>();
            }
            List<Map<String, String>> history = new ArrayList<>();
            for (String json : jsons) {
                try {
                    Map<String, String> turn = objectMapper.readValue(json, new TypeReference<>() {
                    });
                    history.add(turn);
                } catch (Exception ignored) {
                    // 跳过损坏的历史条目
                }
            }
            // 只取最近 maxTurns 条
            int from = Math.max(0, history.size() - maxTurns);
            return new ArrayList<>(history.subList(from, history.size()));
        } catch (Exception e) {
            log.warn("读取会话记忆失败（Redis 不可用？）: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    public void append(String sessionId, String userMessage, String assistantReply, int maxTurns) {
        try {
            List<Map<String, String>> history = load(sessionId, Integer.MAX_VALUE);
            history.add(turn("user", userMessage));
            history.add(turn("assistant", assistantReply));
            if (history.size() > maxTurns) {
                history = history.subList(history.size() - maxTurns, history.size());
            }
            String key = key(sessionId);
            stringRedisTemplate.delete(key);
            List<String> jsons = new ArrayList<>(history.size());
            for (Map<String, String> t : history) {
                jsons.add(objectMapper.writeValueAsString(t));
            }
            stringRedisTemplate.opsForList().rightPushAll(key, jsons);
            stringRedisTemplate.expire(key, TTL_DAYS, TimeUnit.DAYS);
        } catch (Exception e) {
            log.warn("写入会话记忆失败（Redis 不可用？）: {}", e.getMessage());
        }
    }

    public void clear(String sessionId) {
        try {
            stringRedisTemplate.delete(key(sessionId));
        } catch (Exception e) {
            log.warn("清空会话记忆失败（Redis 不可用？）: {}", e.getMessage());
        }
    }

    private Map<String, String> turn(String role, String content) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("content", content);
        return m;
    }

    private String key(String sessionId) {
        return KEY_PREFIX + sessionId;
    }
}
