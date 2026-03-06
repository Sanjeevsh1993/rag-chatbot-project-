package com.example.rag.ingestion;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Orchestrates the full document ingestion pipeline:
 *
 *   PDF bytes / file path
 *       ↓ DocumentHashStore  – SHA-256 dedup (reject if already ingested)
 *       ↓ PdfLoaderService   – extract raw text
 *       ↓ TextCleaner        – normalise whitespace / punctuation
 *       ↓ ChunkService       – split into overlapping chunks
 *       ↓ EmbeddingService   – embed each chunk via Ollama (nomic-embed-text)
 *       ↓ VectorStoreService – persist embeddings + metadata to Qdrant
 *       ↓ DocumentHashStore  – register hash to prevent future duplicates
 *
 * Two ingestion modes:
 *   1. Startup ingestion – controlled by application.yml flags (optional).
 *   2. On-demand        – called by DocumentController for every PDF upload.
 */
@Component
public class IngestionRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(IngestionRunner.class);

    @Value("${ingestion.startup.enabled:false}")
    private boolean startupEnabled;

    @Value("${ingestion.startup.pdf-path:}")
    private String startupPdfPath;

    private final PdfLoaderService   pdfLoaderService;
    private final TextCleaner        textCleaner;
    private final ChunkService       chunkService;
    private final EmbeddingService   embeddingService;
    private final VectorStoreService vectorStoreService;
    private final DocumentHashStore  documentHashStore;

    public IngestionRunner(PdfLoaderService   pdfLoaderService,
                           TextCleaner        textCleaner,
                           ChunkService       chunkService,
                           EmbeddingService   embeddingService,
                           VectorStoreService vectorStoreService,
                           DocumentHashStore  documentHashStore) {
        this.pdfLoaderService   = pdfLoaderService;
        this.textCleaner        = textCleaner;
        this.chunkService       = chunkService;
        this.embeddingService   = embeddingService;
        this.vectorStoreService = vectorStoreService;
        this.documentHashStore  = documentHashStore;
    }

    // ── CommandLineRunner (startup ingestion) ────────────────────────────────

    @Override
    public void run(String... args) throws Exception {
        if (startupEnabled && startupPdfPath != null && !startupPdfPath.isBlank()) {
            log.info("Startup ingestion enabled — loading: {}", startupPdfPath);
            int count = ingestFromPath(startupPdfPath, extractFileName(startupPdfPath));
            log.info("Startup ingestion complete: {} chunks stored.", count);
        }
    }

    // ── Public API (called by DocumentController) ────────────────────────────

    /**
     * Ingest a PDF from the local file system.
     *
     * @param filePath     absolute path to the PDF file
     * @param documentName logical name stored as metadata (e.g. "hr-policy.pdf")
     * @return number of chunks ingested
     * @throws DuplicateDocumentException if the same file has already been ingested
     */
    public int ingestFromPath(String filePath, String documentName) throws Exception {
        log.info("Ingesting PDF from path: {}", filePath);
        // Read bytes to compute hash before extraction
        byte[] bytes = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(filePath));
        return ingestFromBytes(bytes, documentName);
    }

    /**
     * Ingest a PDF from raw bytes (multipart HTTP upload).
     *
     * @param pdfBytes     raw PDF bytes
     * @param documentName logical name stored as metadata
     * @return number of chunks ingested
     * @throws DuplicateDocumentException if the same file content has already been ingested
     */
    public int ingestFromBytes(byte[] pdfBytes, String documentName) throws Exception {
        // ── Deduplication ─────────────────────────────────────────────────────
        String hash = documentHashStore.computeHash(pdfBytes);
        if (documentHashStore.isDuplicate(hash)) {
            log.warn("Duplicate document detected: '{}' (hash {}...)", documentName, hash.substring(0, 8));
            throw new DuplicateDocumentException(documentName, hash);
        }

        log.info("Ingesting PDF from bytes, document: '{}', hash: {}...", documentName, hash.substring(0, 8));
        String rawText = pdfLoaderService.loadFromBytes(pdfBytes);
        int chunks = pipeline(rawText, documentName);

        // Register hash only after a successful ingestion
        documentHashStore.register(hash, documentName);
        return chunks;
    }

    // ── Internal pipeline ────────────────────────────────────────────────────

    private int pipeline(String rawText, String documentName) {
        log.debug("Raw text length: {} chars", rawText.length());

        String cleaned = textCleaner.clean(rawText);
        log.debug("Cleaned text length: {} chars", cleaned.length());

        List<String> chunks = chunkService.chunk(cleaned);
        log.info("Created {} chunks for document '{}'", chunks.size(), documentName);

        // Wrap chunks as TextSegments with document + chunk-index metadata
        List<TextSegment> segments = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            Metadata meta = new Metadata();
            meta.put("document", documentName);
            meta.put("chunk",    String.valueOf(i));
            segments.add(TextSegment.from(chunks.get(i), meta));
        }

        // Embed all segments in one batch call
        List<Embedding> embeddings = embeddingService.embedAll(segments);
        log.info("Generated {} embeddings for '{}'", embeddings.size(), documentName);

        // Persist to Qdrant
        vectorStoreService.store(embeddings, segments);
        log.info("Stored {} chunks in Qdrant for '{}'", chunks.size(), documentName);

        return chunks.size();
    }

    private static String extractFileName(String path) {
        return path.replaceAll(".*[/\\\\]", "");
    }
}
