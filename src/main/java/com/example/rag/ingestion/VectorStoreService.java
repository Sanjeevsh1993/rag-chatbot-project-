package com.example.rag.ingestion;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Thin wrapper around the Qdrant EmbeddingStore.
 *
 * Provides two operations:
 *   store()        – persist a batch of embeddings + text segments
 *   findRelevant() – similarity search for retrieval
 */
@Service
public class VectorStoreService {

    private final EmbeddingStore<TextSegment> embeddingStore;

    public VectorStoreService(EmbeddingStore<TextSegment> embeddingStore) {
        this.embeddingStore = embeddingStore;
    }

    /** Persist embeddings and their associated text segments in Qdrant. */
    public void store(List<Embedding> embeddings, List<TextSegment> segments) {
        embeddingStore.addAll(embeddings, segments);
    }

    /** Return the top-K most similar text segments for a given query embedding. */
    public List<EmbeddingMatch<TextSegment>> findRelevant(Embedding queryEmbedding, int topK) {
        return embeddingStore.findRelevant(queryEmbedding, topK);
    }
}
