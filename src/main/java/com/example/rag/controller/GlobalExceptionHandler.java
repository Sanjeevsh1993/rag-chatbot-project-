package com.example.rag.controller;

import com.example.rag.guardrails.SafetyService;
import com.example.rag.ingestion.DuplicateDocumentException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.ConnectException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Global error handler — converts unhandled exceptions to structured JSON responses.
 *
 * Handled cases:
 *   ConnectException           → 503  (Ollama/Qdrant not running)
 *   DuplicateDocumentException → 409  (document already ingested)
 *   RuntimeException (catch-all) → 500
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // ── 503: Ollama / Qdrant not reachable ───────────────────────────────────

    @ExceptionHandler(ConnectException.class)
    public ResponseEntity<Map<String, String>> handleConnectException(ConnectException ex) {
        log.error("Connection failed: {}", ex.getMessage());
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error",   "AI service unavailable");
        body.put("message", "Cannot connect to Ollama at localhost:11434. "
                + "Please install and start Ollama: https://ollama.com/download, "
                + "then run: ollama pull llama3 && ollama pull nomic-embed-text");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }

    // ── 409: Duplicate document ───────────────────────────────────────────────

    @ExceptionHandler(DuplicateDocumentException.class)
    public ResponseEntity<Map<String, String>> handleDuplicate(DuplicateDocumentException ex) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("status",  "duplicate");
        body.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    // ── 500: Catch-all ────────────────────────────────────────────────────────

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleRuntimeException(RuntimeException ex) {
        // Unwrap nested ConnectException
        Throwable cause = ex;
        while (cause.getCause() != null) {
            cause = cause.getCause();
            if (cause instanceof ConnectException ce) {
                return handleConnectException(ce);
            }
        }
        log.error("Unhandled error: {}", ex.getMessage(), ex);
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error",   "Internal error");
        body.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
