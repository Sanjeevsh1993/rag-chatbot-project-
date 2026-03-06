package com.example.rag.service;

import com.example.rag.guardrails.SafetyService;
import com.example.rag.memory.ConversationMemoryService;
import com.example.rag.memory.ConversationTurn;
import com.example.rag.model.ChatRequest;
import com.example.rag.model.ChatResponse;
import com.example.rag.retrieval.QueryRewriterService;
import com.example.rag.retrieval.RetrieverService;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Full RAG pipeline for the HR Policy chatbot.
 *
 * Request flow:
 *   1.  Safety check          – reject injections / empty / overlong input
 *   2.  Load history          – fetch prior turns for the session (if sessionId given)
 *   3.  Query rewriting       – make follow-up questions standalone
 *   4.  Hybrid retrieval      – vector + BM25 → rerank → top-K chunks
 *   5.  Context guard         – return "not found" when no relevant chunks exist
 *   6.  Prompt construction   – context + history + question
 *   7.  LLM generation        – call Ollama llama3
 *   8.  Memory update         – persist user & assistant turns for the session
 *   9.  Return ChatResponse
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private static final String SYSTEM_PROMPT =
            "You are an HR Policy Assistant for Acme Corp.\n"
            + "Answer the question using ONLY the HR policy information provided in the context below.\n"
            + "If the answer cannot be found in the context, say: "
            + "'I could not find relevant HR policy information to answer your question.'\n"
            + "Be concise, professional, and cite relevant policy details when possible.\n\n";

    private final RetrieverService          retrieverService;
    private final ChatLanguageModel         chatLanguageModel;
    private final ConversationMemoryService memoryService;
    private final SafetyService             safetyService;
    private final QueryRewriterService      queryRewriterService;

    public ChatService(RetrieverService          retrieverService,
                       ChatLanguageModel         chatLanguageModel,
                       ConversationMemoryService memoryService,
                       SafetyService             safetyService,
                       QueryRewriterService      queryRewriterService) {
        this.retrieverService     = retrieverService;
        this.chatLanguageModel    = chatLanguageModel;
        this.memoryService        = memoryService;
        this.safetyService        = safetyService;
        this.queryRewriterService = queryRewriterService;
    }

    // ── Convenience overload (backward-compat, no session) ───────────────────

    public ChatResponse chat(String question) {
        ChatRequest req = new ChatRequest(question);
        return chat(req);
    }

    // ── Main pipeline ────────────────────────────────────────────────────────

    public ChatResponse chat(ChatRequest request) {
        String question  = request.getQuestion();
        String sessionId = request.getSessionId();

        log.info("Chat request — session='{}', question='{}'", sessionId, question);

        // ── 1. Safety check ──────────────────────────────────────────────────
        SafetyService.ValidationResult safety = safetyService.validate(question);
        if (!safety.valid()) {
            log.warn("Rejected unsafe question: {}", safety.reason());
            return new ChatResponse(
                    "I cannot process that request: " + safety.reason(),
                    List.of(), 0, sessionId, false, null);
        }

        // ── 2. Load conversation history ─────────────────────────────────────
        List<ConversationTurn> history = memoryService.getHistory(sessionId);

        // ── 3. Query rewriting ───────────────────────────────────────────────
        String effectiveQuery   = queryRewriterService.rewrite(question, history);
        boolean wasRewritten     = !effectiveQuery.equals(question);
        if (wasRewritten) {
            log.info("Query rewritten: '{}' → '{}'", question, effectiveQuery);
        }

        // ── 4. Retrieve relevant chunks ──────────────────────────────────────
        List<EmbeddingMatch<TextSegment>> matches = retrieverService.retrieve(effectiveQuery);

        // ── 5. Context guard – no relevant information found ─────────────────
        if (matches.isEmpty()) {
            log.warn("No relevant chunks found for question: '{}'", question);
            String noInfoAnswer = "I could not find relevant HR policy information to answer your question. "
                    + "Please make sure the HR policy document has been ingested first.";
            saveMemory(sessionId, question, noInfoAnswer);
            return new ChatResponse(noInfoAnswer, List.of(), 0,
                    sessionId, wasRewritten, wasRewritten ? effectiveQuery : null);
        }

        // ── 6. Build prompt ───────────────────────────────────────────────────
        String context = matches.stream()
                .map(m -> m.embedded().text())
                .collect(Collectors.joining("\n\n---\n\n"));

        List<String> sources = matches.stream()
                .map(m -> m.embedded().metadata().get("document"))
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());

        String historyBlock = memoryService.formatForPrompt(history);

        String prompt = buildPrompt(context, historyBlock, question);

        // ── 7. Generate answer via LLM ────────────────────────────────────────
        log.debug("Sending prompt to LLM ({} chunks, {} chars context)", matches.size(), context.length());
        String answer = chatLanguageModel.generate(prompt);

        // ── 8. Save to memory ─────────────────────────────────────────────────
        saveMemory(sessionId, question, answer);

        log.info("Answer generated using {} chunks from: {}", matches.size(), sources);
        return new ChatResponse(answer, sources, matches.size(),
                sessionId, wasRewritten, wasRewritten ? effectiveQuery : null);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String buildPrompt(String context, String history, String question) {
        StringBuilder sb = new StringBuilder(SYSTEM_PROMPT);
        sb.append("Context:\n").append(context).append("\n\n");
        if (!history.isBlank()) {
            sb.append("Conversation History:\n").append(history).append("\n\n");
        }
        sb.append("User Question:\n").append(question).append("\n\n");
        sb.append("Instruction: Answer strictly using the provided context. "
                + "If the context does not contain the answer, say so.\n\n");
        sb.append("Answer:");
        return sb.toString();
    }

    private void saveMemory(String sessionId, String question, String answer) {
        memoryService.addUserTurn(sessionId, question);
        memoryService.addAssistantTurn(sessionId, answer);
    }
}
