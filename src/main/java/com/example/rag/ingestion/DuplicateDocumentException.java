package com.example.rag.ingestion;

/**
 * Thrown when a document with the same SHA-256 hash has already been ingested.
 * Maps to HTTP 409 Conflict via GlobalExceptionHandler.
 */
public class DuplicateDocumentException extends RuntimeException {

    private final String hash;

    public DuplicateDocumentException(String documentName, String hash) {
        super("Document '" + documentName + "' is already ingested (hash: " + hash.substring(0, 8) + "...)");
        this.hash = hash;
    }

    public String getHash() {
        return hash;
    }
}
