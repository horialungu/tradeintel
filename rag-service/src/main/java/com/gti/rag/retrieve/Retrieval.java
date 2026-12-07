package com.gti.rag.retrieve;

import java.util.List;

/** Result shapes returned by POST /api/rag/search. */
public final class Retrieval {

    private Retrieval() {
    }

    /** A stitched passage with the provenance needed for a citation. pageFrom/pageTo are null for pageless formats. */
    public record Passage(String docId, String title, String source, Integer version, Integer pageFrom,
            Integer pageTo, int chunkFrom, int chunkTo, double score, String header, String text) {
    }

    public record Result(String query, String normalizedQuery, List<String> queriesUsed, boolean grounded,
            double bestScore, List<Passage> passages, List<String> warnings, long latencyMs) {
    }

    public record Request(String query, String commodity, String category, String country, Integer yearFrom) {

        public SearchFilters filters() {
            return new SearchFilters(commodity, category, country, yearFrom);
        }
    }
}
