package com.example.rag.retrieval;

import com.example.rag.memory.ConversationTurn;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Rewrites ambiguous follow-up questions into self-contained standalone questions
 * using the chat LLM and the conversation history.
 *
 * Example:
 *   History:  User: "Tell me about sick leave."
 *             Assistant: "You get 10 days of sick leave per year."
 *   Follow-up: "Can I carry it forward?"
 *   Rewritten: "Can employees carry forward unused sick leave to the next year?"
 *
 * Rewriting is skipped when:
 *   - {@code retrieval.query-rewriting.enabled=false}
 *   - The conversation history is empty (first question in a session)
 *   - The question does not contain pronouns or references that suggest it is a follow-up
 */
@Service
public class QueryRewriterService {

    private static final Logger log = LoggerFactory.getLogger(QueryRewriterService.class);

    @Value("${retrieval.query-rewriting.enabled:true}")
    private boolean enabled;

    private final ChatLanguageModel chatLanguageModel;

    public QueryRewriterService(ChatLanguageModel chatLanguageModel) {
        this.chatLanguageModel = chatLanguageModel;
    }

    /**
     * Rewrite {@code question} into a standalone question given the conversation history.
     *
     * @param question user's raw question
     * @param history  prior conversation turns for the current session
     * @return the rewritten question, or {@code question} unchanged if no rewrite is needed
     */
    public String rewrite(String question, List<ConversationTurn> history) {
        if (!enabled || history.isEmpty() || !looksLikeFollowUp(question)) {
            return question;
        }

        String historyText = history.stream()
                .map(t -> ("user".equals(t.getRole()) ? "User" : "Assistant") + ": " + t.getContent())
                .collect(Collectors.joining("\n"));

        String prompt =
                "Given the conversation history below and a follow-up question, rewrite the " +
                "follow-up question to be a completely standalone question that includes all " +
                "necessary context from the history.\n\n" +
                "Conversation History:\n" + historyText + "\n\n" +
                "Follow-up Question: " + question + "\n\n" +
                "Standalone Question (respond with ONLY the rewritten question, nothing else):";

        try {
            String rewritten = chatLanguageModel.generate(prompt).trim();
            if (!rewritten.isBlank() && !rewritten.equalsIgnoreCase(question)) {
                log.info("Query rewritten: '{}' → '{}'", question, rewritten);
                return rewritten;
            }
        } catch (Exception e) {
            log.warn("Query rewriting failed, using original: {}", e.getMessage());
        }

        return question;
    }

    /**
     * Heuristic: does the question contain pronouns or phrases that imply it refers
     * to something mentioned previously?
     */
    private boolean looksLikeFollowUp(String question) {
        String lower = question.toLowerCase();
        return lower.matches(
                ".*(\\bit\\b|\\bhe\\b|\\bshe\\b|\\bthey\\b|\\bthem\\b|\\btheir\\b|" +
                "\\bthat\\b|\\bthis\\b|\\bthese\\b|\\bthose\\b|\\bthe same\\b|" +
                "\\bprevious\\b|\\babove\\b|\\bmentioned\\b|\\bearlier\\b|" +
                "\\bwhat about\\b|\\bhow about\\b|\\btell me more\\b|" +
                "\\bcan you elaborate\\b|\\balso\\b).*");
    }
}
