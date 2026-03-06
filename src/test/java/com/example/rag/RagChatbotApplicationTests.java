package com.example.rag;

import com.example.rag.ingestion.IngestionRunner;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

/**
 * Verifies that the Spring application context loads without errors.
 *
 * All external service beans (Ollama, Qdrant) are replaced with Mockito mocks
 * so the test passes without requiring running infrastructure.
 */
@SpringBootTest
class RagChatbotApplicationTests {

    // Mock Ollama beans so the context doesn't try to reach localhost:11434
    @MockBean
    private EmbeddingModel embeddingModel;

    @MockBean
    private ChatLanguageModel chatLanguageModel;

    // Mock Qdrant store so the context doesn't try to reach localhost:6334
    @MockBean
    @SuppressWarnings("unchecked")
    private EmbeddingStore<TextSegment> embeddingStore;

    // Mock IngestionRunner to prevent the CommandLineRunner from executing
    @MockBean
    private IngestionRunner ingestionRunner;

    @Test
    void contextLoads() {
        // If the context loads without exception, the test passes.
    }
}
