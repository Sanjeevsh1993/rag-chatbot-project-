package com.example.rag.controller;

import com.example.rag.model.ChatRequest;
import com.example.rag.model.ChatResponse;
import com.example.rag.service.ChatService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoint for HR policy Q&A.
 *
 * POST /chat
 * Content-Type: application/json
 *
 * Stateless request (no memory):
 *   { "question": "What is the company leave policy?" }
 *
 * Stateful request (conversation memory enabled):
 *   { "question": "Can I carry it forward?", "sessionId": "user-abc-123" }
 *
 * Response: { "answer": "...", "sources": [...], "chunksUsed": 3, "sessionId": "...",
 *             "queryRewritten": false, "rewrittenQuestion": null }
 */
@RestController
@RequestMapping("/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping
    public ChatResponse ask(@RequestBody ChatRequest request) {
        return chatService.chat(request);
    }
}
