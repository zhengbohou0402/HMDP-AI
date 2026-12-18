package com.hmdp.ai.dto;

import lombok.Data;

/**
 * AI 对话请求体
 */
@Data
public class ChatRequest {

    /** 会话 id（不传则每次新建会话） */
    private String sessionId;

    /** 用户问题 */
    private String message;

    /** 当前登录用户 id（可选；秒杀下单等写操作用） */
    private Long userId;
}
