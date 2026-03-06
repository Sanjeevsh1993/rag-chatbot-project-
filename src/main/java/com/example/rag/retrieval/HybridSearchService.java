package com.example.rag.retrieval;

import com.example.rag.ingestion.VectorStoreService;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Hybrid search: combines dense vector similarity with sparse BM25 keyword scoring.
 *
 * Strategy
 * --------
 * 1. Fetch a large candidate pool from Qdrant via vector similarity
 *    (topK × {@code expansion-factor}, default 3).
 * 2. Score every candidate with BM25 over the candidates themselves
 *    (no separate full-corpus index is maintained — the vector recall step
 *    serves as the first-pass filter).
 * 3. Normalise both scores to [0, 1] and combine:
 *      hybrid = α × normVector + (1 − α) × normBM25
 *    where α = {@code retrieval.hybrid-search.alpha} (default 0.7).
 * 4. Return the top-K candidates ranked by the hybrid score.
 *
 * Configurable via application.yml:
 *   retrieval.hybrid-search.alpha            (default 0.7)
 *   retrieval.hybrid-search.expansion-factor (default 3)
 */
@Service
public class HybridSearchService {

    private static final Logger log = LoggerFactory.getLogger(HybridSearchService.class);

    // BM25 hyper-parameters (industry-standard defaults)
    private static final float K1 = 1.5f;
    private static final float B  = 0.75f;

    @Value("${retrieval.hybrid-search.alpha:0.7}")
    private float alpha;

    @Value("${retrieval.hybrid-search.expansion-factor:3}")
    private int expansionFactor;

    private final VectorStoreService vectorStoreService;

    public HybridSearchService(VectorStoreService vectorStoreService) {
        this.vectorStoreService = vectorStoreService;
    }

    /**
     * Execute a hybrid vector + BM25 search and return {@code topK} results.
     *
     * @param query          raw query text used for BM25 scoring
     * @param queryEmbedding pre-computed dense embedding of {@code query}
     * @param topK           number of results to return
     */
    public List<EmbeddingMatch<TextSegment>> search(String query,
                                                     Embedding queryEmbedding,
                                                     int topK) {
        int candidateK = Math.max(topK * expansionFactor, topK + 5);
        List<EmbeddingMatch<TextSegment>> candidates =
                vectorStoreService.findRelevant(queryEmbedding, candidateK);

        if (candidates.isEmpty()) return List.of();
        if (candidates.size() <= topK) return candidates;   // not enough for meaningful re-ranking

        // ── BM25 scoring ──────────────────────────────────────────────────────
        String[] queryTokens = tokenize(query);
        float avgDocLen = (float) candidates.stream()
                .mapToInt(m -> tokenize(m.embedded().text()).length)
                .average()
                .orElse(1.0);

        Map<String, Float> bm25Map = new HashMap<>();
        float maxBm25 = 0;
        for (EmbeddingMatch<TextSegment> m : candidates) {
            float score = bm25Score(queryTokens, m.embedded().text(), avgDocLen);
            bm25Map.put(m.embeddingId(), score);
            if (score > maxBm25) maxBm25 = score;
        }
        final float bm25Denom = Math.max(maxBm25, 1e-6f);

        // ── Normalise vector scores ───────────────────────────────────────────
        double maxVec = candidates.stream().mapToDouble(EmbeddingMatch::score).max().orElse(1.0);
        double minVec = candidates.stream().mapToDouble(EmbeddingMatch::score).min().orElse(0.0);
        double vecRange = Math.max(maxVec - minVec, 1e-6);

        // ── Combine and sort ──────────────────────────────────────────────────
        List<EmbeddingMatch<TextSegment>> result = candidates.stream()
                .map(m -> {
                    double normVec  = (m.score() - minVec) / vecRange;
                    double normBm25 = bm25Map.getOrDefault(m.embeddingId(), 0f) / bm25Denom;
                    double hybrid   = alpha * normVec + (1 - alpha) * normBm25;
                    return Map.entry(hybrid, m);
                })
                .sorted(Map.Entry.<Double, EmbeddingMatch<TextSegment>>comparingByKey().reversed())
                .limit(topK)
                .map(Map.Entry::getValue)
                .collect(Collectors.toList());

        log.debug("Hybrid search: {} candidates → {} results (α={})", candidates.size(), result.size(), alpha);
        return result;
    }

    // ── BM25 ─────────────────────────────────────────────────────────────────

    private float bm25Score(String[] queryTokens, String document, float avgDocLen) {
        String[] docTokens = tokenize(document);
        float docLen = docTokens.length;

        Map<String, Integer> tf = new HashMap<>();
        for (String t : docTokens) tf.merge(t, 1, Integer::sum);

        float score = 0;
        for (String term : queryTokens) {
            int f = tf.getOrDefault(term, 0);
            if (f == 0) continue;
            // Simplified IDF: constant positive reward for any term match
            float idf     = (float) Math.log(2.0 + 1.0);
            float tfNorm  = (f * (K1 + 1)) / (f + K1 * (1 - B + B * docLen / avgDocLen));
            score += idf * tfNorm;
        }
        return score;
    }

    private String[] tokenize(String text) {
        return text.toLowerCase()
                .replaceAll("[^a-z0-9 ]", " ")
                .trim()
                .split("\\s+");
    }
}
