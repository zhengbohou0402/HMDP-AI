package com.hmdp.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 对话响应体
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatReply {

    private String sessionId;

    private String reply;

    /** 是否命中回答缓存（未调用大模型） */
    private Boolean cached;
}
