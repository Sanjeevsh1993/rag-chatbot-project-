package com.example.rag.memory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * In-memory conversation history store.
 *
 * Maps session IDs to an ordered list of user/assistant turns.
 * The window is capped at {@code memory.max-turns} (default 10) to keep
 * prompts manageable.  History is lost on application restart — wire in
 * Redis for persistence (see README).
 *
 * Sessions with a null or blank ID are silently ignored so that stateless
 * callers (no sessionId in the request) still work without error.
 */
@Service
public class ConversationMemoryService {

    private static final Logger log = LoggerFactory.getLogger(ConversationMemoryService.class);

    @Value("${memory.max-turns:10}")
    private int maxTurns;

    /** sessionId → list of turns, oldest first */
    private final Map<String, List<ConversationTurn>> sessions = new ConcurrentHashMap<>();

    // ── Write ────────────────────────────────────────────────────────────────

    public void addUserTurn(String sessionId, String question) {
        addTurn(sessionId, "user", question);
    }

    public void addAssistantTurn(String sessionId, String answer) {
        addTurn(sessionId, "assistant", answer);
    }

    public void clearHistory(String sessionId) {
        if (isBlank(sessionId)) return;
        sessions.remove(sessionId);
        log.info("Cleared conversation history for session '{}'", sessionId);
    }

    // ── Read ─────────────────────────────────────────────────────────────────

    /** Returns an unmodifiable view of the session history, oldest first. */
    public List<ConversationTurn> getHistory(String sessionId) {
        if (isBlank(sessionId)) return List.of();
        return Collections.unmodifiableList(sessions.getOrDefault(sessionId, List.of()));
    }

    /**
     * Format the history as a human-readable block ready to inject into a prompt.
     * Returns an empty string if there is no history.
     */
    public String formatForPrompt(List<ConversationTurn> history) {
        if (history.isEmpty()) return "";
        return history.stream()
                .map(t -> ("user".equals(t.getRole()) ? "User" : "Assistant") + ": " + t.getContent())
                .collect(Collectors.joining("\n"));
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void addTurn(String sessionId, String role, String content) {
        if (isBlank(sessionId)) return;
        sessions.computeIfAbsent(sessionId, k -> Collections.synchronizedList(new ArrayList<>()))
                .add(new ConversationTurn(role, content));
        trim(sessionId);
        log.debug("Session '{}': added {} turn (history size={})", sessionId, role, sessions.get(sessionId).size());
    }

    private void trim(String sessionId) {
        List<ConversationTurn> turns = sessions.get(sessionId);
        if (turns != null && turns.size() > maxTurns) {
            turns.subList(0, turns.size() - maxTurns).clear();
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
