package com.example.rag.model;

/**
 * Request body for POST /chat
 *
 * Example JSON (stateless — no memory):
 * {
 *   "question": "What is the company leave policy?"
 * }
 *
 * Example JSON (with session — enables conversation memory):
 * {
 *   "question": "Can I carry it forward?",
 *   "sessionId": "user-abc-123"
 * }
 *
 * sessionId is optional. Omitting it disables conversation memory for that request.
 */
public class ChatRequest {

    private String question;
    private String sessionId;   // optional – ties the request to a conversation session

    public ChatRequest() {}

    public ChatRequest(String question) {
        this.question = question;
    }

    public String getQuestion()              { return question; }
    public void   setQuestion(String q)      { this.question = q; }

    public String getSessionId()             { return sessionId; }
    public void   setSessionId(String sid)   { this.sessionId = sid; }
}
