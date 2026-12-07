package com.gti.rag.ingest;

import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Read-only inspection of the Qdrant collection over its REST API. Spring AI's VectorStore cannot list or count
 * points, but reconciliation, orphan detection and chunk sampling need exactly that.
 */
@Component
public class QdrantAdmin {

    private final RestClient client;
    private final String collection;

    public QdrantAdmin(@Value("${QDRANT_HOST:localhost}") String host,
            @Value("${QDRANT_REST_PORT:6333}") int port,
            @Value("${spring.ai.vectorstore.qdrant.collection-name}") String collection) {
        // HTTP/1.1 explicitly: the JDK client's h2c upgrade attempt makes Qdrant's REST port return a cut-off body.
        HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
        this.client = RestClient.builder().baseUrl("http://" + host + ":" + port)
            .requestFactory(new JdkClientHttpRequestFactory(http)).build();
        this.collection = collection;
    }

    /** Exact number of points that belong to the document. */
    @SuppressWarnings("unchecked")
    public long count(String docId) {
        Map<String, Object> body = Map.of("filter", docFilter(docId), "exact", true);
        Map<String, Object> res = client.post().uri("/collections/{c}/points/count", collection).body(body)
            .retrieve().body(Map.class);
        return ((Number) ((Map<String, Object>) res.get("result")).get("count")).longValue();
    }

    /** Every distinct doc_id present in the collection (scrolls through all points, payload doc_id only). */
    @SuppressWarnings("unchecked")
    public Set<String> allDocIds() {
        Set<String> ids = new LinkedHashSet<>();
        Object offset = null;
        do {
            Map<String, Object> body = new java.util.HashMap<>();
            body.put("limit", 256);
            body.put("with_payload", List.of("doc_id"));
            body.put("with_vector", false);
            if (offset != null) {
                body.put("offset", offset);
            }
            Map<String, Object> result = (Map<String, Object>) client.post()
                .uri("/collections/{c}/points/scroll", collection).body(body).retrieve().body(Map.class)
                .get("result");
            for (Map<String, Object> point : (List<Map<String, Object>>) result.get("points")) {
                Object docId = ((Map<String, Object>) point.get("payload")).get("doc_id");
                if (docId != null) {
                    ids.add(docId.toString());
                }
            }
            offset = result.get("next_page_offset");
        } while (offset != null);
        return ids;
    }

    /** Up to {@code limit} chunks of the document with their payload (text and metadata), for manual inspection. */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> sample(String docId, int limit) {
        Map<String, Object> body = Map.of("filter", docFilter(docId), "limit", Math.max(1, Math.min(limit, 200)),
                "with_payload", true, "with_vector", false);
        Map<String, Object> result = (Map<String, Object>) client.post()
            .uri("/collections/{c}/points/scroll", collection).body(body).retrieve().body(Map.class).get("result");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> point : (List<Map<String, Object>>) result.get("points")) {
            out.add((Map<String, Object>) point.get("payload"));
        }
        return out;
    }

    private static Map<String, Object> docFilter(String docId) {
        return Map.of("must", List.of(Map.of("key", "doc_id", "match", Map.of("value", docId))));
    }
}