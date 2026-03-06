package com.example.rag.retrieval;

import com.example.rag.ingestion.VectorStoreService;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Orchestrates the three-stage retrieval pipeline:
 *
 *   1. Embed the (possibly rewritten) query → dense vector
 *   2. Hybrid search: vector similarity + BM25 keyword scoring → candidates
 *   3. Rerank:        keyword-overlap + phrase matching → final top-K
 *
 * Configurable via application.yml:
 *   retrieval.top-k       – final number of chunks returned (default 5)
 *   retrieval.min-score   – similarity threshold filter      (default 0.0)
 */
@Service
public class RetrieverService {

    private static final Logger log = LoggerFactory.getLogger(RetrieverService.class);

    @Value("${retrieval.top-k:5}")
    private int topK;

    @Value("${retrieval.min-score:0.0}")
    private double minScore;

    private final QueryEmbeddingService queryEmbeddingService;
    private final HybridSearchService   hybridSearchService;
    private final RerankerService       rerankerService;

    public RetrieverService(QueryEmbeddingService queryEmbeddingService,
                            HybridSearchService   hybridSearchService,
                            RerankerService       rerankerService) {
        this.queryEmbeddingService = queryEmbeddingService;
        this.hybridSearchService   = hybridSearchService;
        this.rerankerService       = rerankerService;
    }

    /**
     * Retrieve the most relevant text chunks for the given query.
     *
     * @param query user's (possibly rewritten) natural-language question
     * @return ordered list of matching segments, highest relevance first
     */
    public List<EmbeddingMatch<TextSegment>> retrieve(String query) {
        // Step 1: Embed
        Embedding queryEmbedding = queryEmbeddingService.embed(query);

        // Step 2: Hybrid search (vector + BM25) over a larger candidate pool
        List<EmbeddingMatch<TextSegment>> candidates =
                hybridSearchService.search(query, queryEmbedding, topK * 2);

        // Step 3: Rerank to get the final top-K
        List<EmbeddingMatch<TextSegment>> reranked =
                rerankerService.rerank(query, candidates, topK);

        // Step 4: Apply minimum score filter
        List<EmbeddingMatch<TextSegment>> filtered = reranked.stream()
                .filter(m -> m.score() >= minScore)
                .collect(Collectors.toList());

        log.debug("Retrieved {}/{} chunks for query '{}' (min-score={})",
                filtered.size(), reranked.size(), query, minScore);
        return filtered;
    }
}
