package com.gti.rag.config;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** All tunables of the RAG pipeline. Bound from the app.rag.* properties. */
@ConfigurationProperties(prefix = "app.rag")
public record RagProperties(
        @DefaultValue Chunking chunking,
        @DefaultValue Retrieval retrieval,
        @DefaultValue Expansion expansion,
        @DefaultValue Rerank rerank,
        @DefaultValue Upload upload,
        @DefaultValue("./data/manifest.json") String manifestPath,
        @DefaultValue("gemini-embedding-001") String embeddingModel,
        Map<String, String> acronyms) {

    public record Chunking(@DefaultValue("180") int sizeWords, @DefaultValue("30") int overlapWords) {
    }

    public record Retrieval(@DefaultValue("20") int topK, @DefaultValue("5") int finalK,
            @DefaultValue("0.55") double similarityThreshold, @DefaultValue("1") int stitchRadius,
            @DefaultValue("2000") int stitchTokenBudget) {
    }

    public record Expansion(@DefaultValue("true") boolean enabled, @DefaultValue("3") int variants,
            @DefaultValue("6000") long timeoutMs) {
    }

    public record Rerank(@DefaultValue("true") boolean enabled, @DefaultValue("8000") long timeoutMs) {
    }

    public record Upload(@DefaultValue("25") int maxMb, @DefaultValue("10") int asyncThresholdMb) {
    }
}
