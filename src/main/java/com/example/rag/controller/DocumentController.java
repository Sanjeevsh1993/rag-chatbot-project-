package com.example.rag.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.rag.ingestion.DuplicateDocumentException;
import com.example.rag.ingestion.IngestionRunner;

/**
 * REST endpoint for uploading and ingesting HR policy documents.
 *
 * POST /documents/ingest
 * Content-Type: multipart/form-data
 *
 * Form fields:
 *   file         (required) – the PDF file to ingest
 *   documentName (optional) – logical name stored as metadata; defaults to the uploaded filename
 *
 * Example (curl):
 *   curl -F "file=@hr-policy.pdf" http://localhost:9099/documents/ingest
 *
 * Status codes:
 *   200 – success, returns { "status": "success", "document": "...", "chunksIngested": N }
 *   400 – empty file
 *   409 – document already ingested (duplicate hash)
 *   500 – ingestion pipeline error
 */
@RestController
@RequestMapping("/documents")
public class DocumentController {

    private static final Logger log = LoggerFactory.getLogger(DocumentController.class);

    private final IngestionRunner ingestionRunner;

    public DocumentController(IngestionRunner ingestionRunner) {
        this.ingestionRunner = ingestionRunner;
    }

    @PostMapping(value = "/ingest", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> ingest(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "documentName", required = false) String documentName) {

        String name = (documentName != null && !documentName.isBlank())
                ? documentName
                : file.getOriginalFilename();

        log.info("Received ingestion request for document: '{}'", name);

        try {
            if (file.isEmpty()) {
                return error("Uploaded file is empty.", HttpStatus.BAD_REQUEST);
            }

            int chunks = ingestionRunner.ingestFromBytes(file.getBytes(), name);

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("status",         "success");
            response.put("document",        name);
            response.put("chunksIngested",  chunks);
            response.put("message",         "Document ingested successfully. You can now ask questions about it.");
            return ResponseEntity.ok(response);

        } catch (DuplicateDocumentException ex) {
            log.warn("Duplicate document rejected: '{}' (hash {}...)", name, ex.getHash().substring(0, 8));
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status",  "duplicate");
            body.put("document", name);
            body.put("message", ex.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(body);

        } catch (Exception e) {
            log.error("Ingestion failed for '{}': {}", name, e.getMessage(), e);
            return error("Ingestion failed: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private ResponseEntity<Map<String, Object>> error(String message, HttpStatus status) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status",  "error");
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
