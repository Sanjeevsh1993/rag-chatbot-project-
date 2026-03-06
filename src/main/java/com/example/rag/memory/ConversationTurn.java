package com.example.rag.memory;

import java.time.LocalDateTime;

/**
 * A single message in a conversation — either from the user or the assistant.
 */
public class ConversationTurn {

    private final String role;      // "user" | "assistant"
    private final String content;
    private final LocalDateTime timestamp;

    public ConversationTurn(String role, String content) {
        this.role      = role;
        this.content   = content;
        this.timestamp = LocalDateTime.now();
    }

    public String getRole()             { return role; }
    public String getContent()          { return content; }
    public LocalDateTime getTimestamp() { return timestamp; }

    @Override
    public String toString() {
        return role + ": " + content;
    }
}
