package com.example.rag.ingestion;

import org.springframework.stereotype.Service;

/**
 * Normalises raw PDF text before chunking.
 *
 * Steps:
 *  1. Collapse all whitespace (tabs, newlines, multiple spaces) to a single space.
 *  2. Remove characters that are not useful for semantic retrieval while keeping
 *     common punctuation that appears in HR policy documents.
 *  3. Trim leading / trailing whitespace.
 */
@Service
public class TextCleaner {

    public String clean(String text) {
        return text
                // Step 1: normalise all whitespace to single space
                .replaceAll("\\s+", " ")
                // Step 2: keep letters, digits, spaces and useful punctuation
                .replaceAll("[^a-zA-Z0-9 .,;:!?'()\\-/%]", "")
                // Step 3: trim
                .trim();
    }
}
