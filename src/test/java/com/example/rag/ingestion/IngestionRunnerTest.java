package com.example.rag.ingestion;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IngestionRunnerTest {

    @Mock private PdfLoaderService   pdfLoaderService;
    @Mock private TextCleaner        textCleaner;
    @Mock private ChunkService       chunkService;
    @Mock private EmbeddingService   embeddingService;
    @Mock private VectorStoreService vectorStoreService;
    @Mock private DocumentHashStore  documentHashStore;

    private IngestionRunner runner;

    @BeforeEach
    void setUp() {
        runner = new IngestionRunner(
                pdfLoaderService, textCleaner, chunkService,
                embeddingService, vectorStoreService, documentHashStore);

        // Default stubs — lenient because commandLineRunner test doesn't hit hash logic
        lenient().when(documentHashStore.computeHash(any())).thenReturn("abc123deadbeef00");
        lenient().when(documentHashStore.isDuplicate(anyString())).thenReturn(false);
    }

    @Test
    void ingestFromBytes_runsPipelineAndReturnsChunkCount() throws Exception {
        byte[] pdfBytes = "fake-pdf".getBytes();
        String docName  = "hr-policy.pdf";
        String raw      = "Leave Policy: Employees get 20 days annual leave per year.";
        String cleaned  = "Leave Policy Employees get 20 days annual leave per year.";
        List<String> chunks = List.of(
                "Leave Policy Employees get 20 days annual leave per year.",
                "Sick leave is 10 days per year.");

        float[] v = new float[768];
        List<Embedding> embeddings = List.of(Embedding.from(v), Embedding.from(v));

        when(pdfLoaderService.loadFromBytes(pdfBytes)).thenReturn(raw);
        when(textCleaner.clean(raw)).thenReturn(cleaned);
        when(chunkService.chunk(cleaned)).thenReturn(chunks);
        when(embeddingService.embedAll(anyList())).thenReturn(embeddings);

        int result = runner.ingestFromBytes(pdfBytes, docName);

        assertThat(result).isEqualTo(2);
        verify(vectorStoreService).store(eq(embeddings), anyList());
        verify(documentHashStore).register(anyString(), eq(docName));
    }

    @Test
    void ingestFromBytes_attachesDocumentMetadataToSegments() throws Exception {
        byte[] pdfBytes = "fake-pdf".getBytes();
        String docName  = "hr-policy.pdf";

        when(pdfLoaderService.loadFromBytes(pdfBytes)).thenReturn("raw text");
        when(textCleaner.clean("raw text")).thenReturn("raw text");
        when(chunkService.chunk("raw text")).thenReturn(List.of("chunk-one", "chunk-two"));
        when(embeddingService.embedAll(anyList()))
                .thenReturn(List.of(Embedding.from(new float[768]), Embedding.from(new float[768])));

        runner.ingestFromBytes(pdfBytes, docName);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TextSegment>> segCaptor = ArgumentCaptor.forClass(List.class);
        verify(vectorStoreService).store(anyList(), segCaptor.capture());

        List<TextSegment> segments = segCaptor.getValue();
        assertThat(segments).hasSize(2);
        assertThat(segments.get(0).metadata().get("document")).isEqualTo("hr-policy.pdf");
        assertThat(segments.get(0).metadata().get("chunk")).isEqualTo("0");
        assertThat(segments.get(1).metadata().get("chunk")).isEqualTo("1");
    }

    @Test
    void ingestFromBytes_propagatesExceptionOnPdfLoadFailure() throws Exception {
        when(pdfLoaderService.loadFromBytes(any())).thenThrow(new RuntimeException("Corrupt PDF"));

        assertThatThrownBy(() -> runner.ingestFromBytes(new byte[0], "bad.pdf"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Corrupt PDF");

        verifyNoInteractions(textCleaner, chunkService, embeddingService, vectorStoreService);
    }

    @Test
    void ingestFromBytes_throwsDuplicateExceptionForAlreadyIngestedDoc() {
        byte[] pdfBytes = "same-content".getBytes();
        when(documentHashStore.isDuplicate(anyString())).thenReturn(true);

        assertThatThrownBy(() -> runner.ingestFromBytes(pdfBytes, "hr-policy.pdf"))
                .isInstanceOf(DuplicateDocumentException.class)
                .hasMessageContaining("hr-policy.pdf");

        verifyNoInteractions(pdfLoaderService, textCleaner, chunkService, embeddingService, vectorStoreService);
    }

    @Test
    void commandLineRunner_doesNothingWhenStartupDisabled() throws Exception {
        // startupEnabled defaults to false, startupPdfPath is blank
        runner.run();

        verifyNoInteractions(pdfLoaderService);
    }
}
