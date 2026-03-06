package com.example.rag.model;

import java.util.List;

/**
 * Response body for POST /chat
 *
 * Example JSON:
 * {
 *   "answer":           "Employees are entitled to 20 days of paid annual leave per year.",
 *   "sources":          ["hr-policy.pdf"],
 *   "chunksUsed":       3,
 *   "sessionId":        "user-abc-123",
 *   "queryRewritten":   false,
 *   "rewrittenQuestion": null
 * }
 */
public class ChatResponse {

    private String       answer;
    private List<String> sources;
    private int          chunksUsed;
    private String       sessionId;
    private boolean      queryRewritten;
    private String       rewrittenQuestion;   // non-null only when queryRewritten=true

    // ── Constructors ─────────────────────────────────────────────────────────

    public ChatResponse() {}

    /** Convenience constructor for stateless / backward-compat responses. */
    public ChatResponse(String answer, List<String> sources, int chunksUsed) {
        this.answer     = answer;
        this.sources    = sources;
        this.chunksUsed = chunksUsed;
    }

    /** Full constructor. */
    public ChatResponse(String answer, List<String> sources, int chunksUsed,
                        String sessionId, boolean queryRewritten, String rewrittenQuestion) {
        this.answer            = answer;
        this.sources           = sources;
        this.chunksUsed        = chunksUsed;
        this.sessionId         = sessionId;
        this.queryRewritten    = queryRewritten;
        this.rewrittenQuestion = rewrittenQuestion;
    }

    // ── Getters / setters ─────────────────────────────────────────────────────

    public String       getAnswer()             { return answer; }
    public void         setAnswer(String a)      { this.answer = a; }

    public List<String> getSources()             { return sources; }
    public void         setSources(List<String> s) { this.sources = s; }

    public int          getChunksUsed()          { return chunksUsed; }
    public void         setChunksUsed(int c)     { this.chunksUsed = c; }

    public String       getSessionId()           { return sessionId; }
    public void         setSessionId(String sid) { this.sessionId = sid; }

    public boolean      isQueryRewritten()        { return queryRewritten; }
    public void         setQueryRewritten(boolean r) { this.queryRewritten = r; }

    public String       getRewrittenQuestion()   { return rewrittenQuestion; }
    public void         setRewrittenQuestion(String rq) { this.rewrittenQuestion = rq; }
}
