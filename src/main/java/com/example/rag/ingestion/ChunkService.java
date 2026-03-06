package com.example.rag.ingestion;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits cleaned text into overlapping fixed-size chunks.
 *
 * Configurable via application.yml:
 *   ingestion.chunk-size    – target characters per chunk  (default 500)
 *   ingestion.chunk-overlap – overlapping chars with the previous chunk (default 50)
 *
 * The splitter snaps each chunk boundary to the nearest word boundary so no
 * word is cut in the middle.
 */
@Service
public class ChunkService {

    @Value("${ingestion.chunk-size:500}")
    private int chunkSize;

    @Value("${ingestion.chunk-overlap:50}")
    private int chunkOverlap;

    public List<String> chunk(String text) {
        List<String> chunks = new ArrayList<>();
        int length = text.length();
        int start = 0;

        while (start < length) {
            int end = Math.min(start + chunkSize, length);

            // Snap forward to the nearest word boundary to avoid cutting mid-word
            if (end < length) {
                int boundary = end;
                while (boundary > start && text.charAt(boundary) != ' ') {
                    boundary--;
                }
                // If no space found (very long word), just cut at chunkSize
                if (boundary > start) {
                    end = boundary;
                }
            }

            String chunk = text.substring(start, end).trim();
            if (!chunk.isEmpty()) {
                chunks.add(chunk);
            }

            // Advance start, subtracting overlap so consecutive chunks share context
            int next = end - chunkOverlap;
            if (next <= start) {
                next = end; // guard against infinite loop when overlap >= chunkSize
            }
            // Skip leading whitespace for the next chunk
            while (next < length && text.charAt(next) == ' ') {
                next++;
            }
            start = next;
        }

        return chunks;
    }
}
