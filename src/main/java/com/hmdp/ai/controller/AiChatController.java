package com.hmdp.ai.controller;

import com.hmdp.ai.dto.ChatReply;
import com.hmdp.ai.dto.ChatRequest;
import com.hmdp.ai.service.AiChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI Copilot 对话接口（AI 导购 / 运营助手）。
 * <p>
 * POST /ai/chat  body: {"sessionId":"可选","message":"问题","userId":可选}
 */
@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
public class AiChatController {

    private final AiChatService aiChatService;

    @PostMapping("/chat")
    public ChatReply chat(@RequestBody ChatRequest request) {
        return aiChatService.chat(request.getSessionId(), request.getMessage(), request.getUserId());
    }
}
