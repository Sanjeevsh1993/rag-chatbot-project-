package com.example.rag.ingestion;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Thin wrapper around the Ollama EmbeddingModel.
 *
 * Converts plain text strings or TextSegments into dense vector embeddings
 * using the nomic-embed-text model (768-dimensional).
 */
@Service
public class EmbeddingService {

    private final EmbeddingModel embeddingModel;

    public EmbeddingService(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    /** Embed a single string query. */
    public Embedding embed(String text) {
        return embeddingModel.embed(text).content();
    }

    /** Embed a batch of TextSegments in one call (more efficient than looping). */
    public List<Embedding> embedAll(List<TextSegment> segments) {
        return embeddingModel.embedAll(segments).content();
    }
}
