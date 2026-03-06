package com.example.rag.ingestion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory registry of ingested document SHA-256 hashes.
 *
 * Prevents the same document from being ingested multiple times within a
 * single application lifecycle.  On restart the store is empty — use a
 * persistent store (e.g. Redis or a DB table) for cross-restart dedup.
 */
@Component
public class DocumentHashStore {

    private static final Logger log = LoggerFactory.getLogger(DocumentHashStore.class);

    private final Set<String> registeredHashes = ConcurrentHashMap.newKeySet();

    /** Compute the SHA-256 hex digest of the given bytes. */
    public String computeHash(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    /** Return {@code true} if this hash has already been registered. */
    public boolean isDuplicate(String hash) {
        return registeredHashes.contains(hash);
    }

    /** Register a hash after a successful ingestion. */
    public void register(String hash, String documentName) {
        registeredHashes.add(hash);
        log.info("Registered document hash {}... for '{}'", hash.substring(0, 8), documentName);
    }

    /** Number of distinct documents currently registered. */
    public int size() {
        return registeredHashes.size();
    }
}
