package com.example.rag.retrieval;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Lightweight reranker that reorders retrieved chunks before they are passed to the LLM.
 *
 * Scoring combines:
 *   - The original similarity score (from vector/hybrid search)
 *   - Keyword overlap: fraction of meaningful query terms found in the chunk
 *   - Exact phrase boost: additional reward if the full query phrase appears verbatim
 *
 * This avoids the latency and cost of a dedicated cross-encoder model while still
 * nudging the most keyword-dense, topically relevant chunks to the top.
 *
 * Configure weights via application.yml:
 *   retrieval.reranker.enabled         (default true)
 *   retrieval.reranker.keyword-weight  (default 0.3)
 */
@Service
public class RerankerService {

    private static final Logger log = LoggerFactory.getLogger(RerankerService.class);

    @Value("${retrieval.reranker.enabled:true}")
    private boolean enabled;

    @Value("${retrieval.reranker.keyword-weight:0.3}")
    private double keywordWeight;

    /**
     * Rerank {@code matches} and return the best {@code topK}.
     *
     * @param query   the (possibly rewritten) user question
     * @param matches candidates from hybrid search
     * @param topK    maximum number of chunks to return
     */
    public List<EmbeddingMatch<TextSegment>> rerank(String query,
                                                     List<EmbeddingMatch<TextSegment>> matches,
                                                     int topK) {
        if (!enabled || matches.size() <= 1) {
            return matches.stream().limit(topK).collect(Collectors.toList());
        }

        String[] queryTerms  = tokenize(query);
        Set<String> querySet  = new HashSet<>(Arrays.asList(queryTerms));
        String      queryPhrase = String.join(" ", queryTerms);

        // Normalise original scores
        double maxScore  = matches.stream().mapToDouble(EmbeddingMatch::score).max().orElse(1.0);
        double minScore  = matches.stream().mapToDouble(EmbeddingMatch::score).min().orElse(0.0);
        double scoreRange = Math.max(maxScore - minScore, 1e-6);

        List<EmbeddingMatch<TextSegment>> reranked = matches.stream()
                .map(m -> {
                    double normOriginal  = (m.score() - minScore) / scoreRange;
                    double keywordScore  = keywordScore(querySet, queryTerms, queryPhrase, m.embedded().text());
                    double finalScore    = (1 - keywordWeight) * normOriginal + keywordWeight * keywordScore;
                    // Wrap in a proxy match preserving all fields but using the rerank score
                    return Map.entry(finalScore, m);
                })
                .sorted(Map.Entry.<Double, EmbeddingMatch<TextSegment>>comparingByKey().reversed())
                .limit(topK)
                .map(Map.Entry::getValue)
                .collect(Collectors.toList());

        log.debug("Reranker: reordered {} matches → top {}", matches.size(), topK);
        return reranked;
    }

    // ── Keyword scoring ───────────────────────────────────────────────────────

    /**
     * Returns a score in [0, 1] based on how many query terms appear in the chunk
     * and whether the full query phrase is present verbatim.
     */
    private double keywordScore(Collection<String> querySet,
                                String[]           queryTerms,
                                String             queryPhrase,
                                String             chunkText) {
        String chunkLower = chunkText.toLowerCase();
        Set<String> chunkTokenSet = new HashSet<>(Arrays.asList(tokenize(chunkText)));

        long meaningful = querySet.stream().filter(t -> t.length() > 3).count();
        long matched    = querySet.stream()
                .filter(t -> t.length() > 3)
                .filter(chunkTokenSet::contains)
                .count();

        double termOverlap = meaningful > 0 ? (double) matched / meaningful : 0.0;
        double phraseBoost = chunkLower.contains(queryPhrase) ? 0.2 : 0.0;

        return Math.min(1.0, termOverlap + phraseBoost);
    }

    private String[] tokenize(String text) {
        return text.toLowerCase()
                .replaceAll("[^a-z0-9 ]", " ")
                .trim()
                .split("\\s+");
    }
}
