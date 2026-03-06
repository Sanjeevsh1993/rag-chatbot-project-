package com.example.rag.retrieval;

import com.example.rag.ingestion.EmbeddingService;
import dev.langchain4j.data.embedding.Embedding;
import org.springframework.stereotype.Service;

/**
 * Converts a user's natural-language question into a dense vector embedding
 * so it can be compared against stored document embeddings in Qdrant.
 *
 * Delegates to EmbeddingService which calls Ollama (nomic-embed-text).
 */
@Service
public class QueryEmbeddingService {

    private final EmbeddingService embeddingService;

    public QueryEmbeddingService(EmbeddingService embeddingService) {
        this.embeddingService = embeddingService;
    }

    public Embedding embed(String query) {
        return embeddingService.embed(query);
    }
}
