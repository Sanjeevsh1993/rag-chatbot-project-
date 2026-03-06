package com.example.rag.config;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.qdrant.QdrantEmbeddingStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * Creates the Qdrant EmbeddingStore bean and ensures the vector collection
 * exists before the application starts accepting requests.
 *
 * Qdrant ports:
 *   6333 → REST API  (used here for collection management)
 *   6334 → gRPC API  (used by LangChain4j for read/write operations)
 *
 * Start Qdrant with:
 *   docker-compose up -d
 */
@Configuration
public class VectorDBConfig {

    private static final Logger log = LoggerFactory.getLogger(VectorDBConfig.class);

    @Value("${qdrant.host}")
    private String host;

    @Value("${qdrant.grpc-port}")
    private int grpcPort;

    @Value("${qdrant.rest-port}")
    private int restPort;

    @Value("${qdrant.collection}")
    private String collection;

    @Value("${qdrant.vector-size:768}")
    private int vectorSize;

    /**
     * Initialises the Qdrant collection (if absent) then builds the store bean.
     */
    @Bean
    public EmbeddingStore<TextSegment> embeddingStore() {
        ensureCollectionExists();
        return QdrantEmbeddingStore.builder()
                .host(host)
                .port(grpcPort)
                .collectionName(collection)
                .build();
    }

    // ── private helpers ──────────────────────────────────────────────────────

    private void ensureCollectionExists() {
        RestTemplate rt = new RestTemplate();
        String collectionUrl = "http://" + host + ":" + restPort + "/collections/" + collection;
        try {
            rt.getForObject(collectionUrl, String.class);
            log.info("Qdrant collection '{}' already exists.", collection);
        } catch (HttpClientErrorException.NotFound e) {
            log.info("Qdrant collection '{}' not found — creating it...", collection);
            createCollection(rt, collectionUrl);
        } catch (Exception e) {
            // Qdrant may not be running yet; log warning and continue.
            log.warn("Cannot reach Qdrant REST API at {} — skipping collection init: {}",
                    collectionUrl, e.getMessage());
        }
    }

    private void createCollection(RestTemplate rt, String url) {
        Map<String, Object> vectors = new HashMap<>();
        vectors.put("size", vectorSize);
        vectors.put("distance", "Cosine");

        Map<String, Object> body = new HashMap<>();
        body.put("vectors", vectors);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        rt.put(url, new HttpEntity<>(body, headers));
        log.info("Qdrant collection '{}' created (dim={}, distance=Cosine).", collection, vectorSize);
    }
}
