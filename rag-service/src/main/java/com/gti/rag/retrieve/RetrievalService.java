package com.gti.rag.retrieve;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.gti.rag.config.RagProperties;
import com.gti.rag.retrieve.Retrieval.Passage;
import com.gti.rag.retrieve.Retrieval.Result;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.stereotype.Service;

/**
 * Pipeline: normalize -> expand (multi-query) -> filtered vector search per query -> reciprocal rank fusion ->
 * similarity threshold -> rerank -> neighbour stitching -> citation headers.
 */
@Service
public class RetrievalService {

    private static final Logger log = LoggerFactory.getLogger(RetrievalService.class);
    private static final int RRF_K = 60;

    private final VectorStore vectorStore;
    private final QueryNormalizer normalizer;
    private final QueryExpander expander;
    private final Reranker reranker;
    private final NeighborStitcher stitcher;
    private final RagProperties props;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public RetrievalService(VectorStore vectorStore, QueryNormalizer normalizer, QueryExpander expander,
            Reranker reranker, NeighborStitcher stitcher, RagProperties props) {
        this.vectorStore = vectorStore;
        this.normalizer = normalizer;
        this.expander = expander;
        this.reranker = reranker;
        this.stitcher = stitcher;
        this.props = props;
    }

    /** Options that can switch the optional LLM stages off, used by the evaluation to compare configurations. */
    public record Options(boolean expand, boolean rerank) {
    }

    public Result search(String originalQuery, SearchFilters filters) {
        return search(originalQuery, filters, new Options(props.expansion().enabled(), props.rerank().enabled()));
    }

    public Result search(String originalQuery, SearchFilters filters, Options options) {
        long start = System.nanoTime();
        String normalized = normalizer.normalize(originalQuery);
        if (normalized.isBlank()) {
            throw new IllegalArgumentException("query must not be empty");
        }
        log.info("Search original='{}' normalized='{}'", originalQuery, normalized);

        List<String> queries = new ArrayList<>();
        queries.add(normalized);
        if (options.expand()) {
            queries.addAll(expander.expand(normalized));
        }

        Filter.Expression expression = filters == null ? null : filters.toExpression();
        List<List<Document>> perQuery;
        try {
            perQuery = queries.stream()
                .map(q -> CompletableFuture.supplyAsync(() -> vectorSearch(q, expression), executor))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .toList();
        }
        catch (CompletionException ex) {
            // Typically the embedding provider (quota, outage) or Qdrant. Reported as 503 by the API layer.
            throw new IllegalStateException("Vector search failed: " + Causes.root(ex), ex);
        }
        List<String> warnings = new ArrayList<>();
        double best = perQuery.stream().flatMap(List::stream).map(RetrievalService::score)
            .max(Comparator.naturalOrder()).orElse(0.0);
        double threshold = props.retrieval().similarityThreshold();
        if (best < threshold) {
            warnings.add("No document is similar enough to the question (best similarity " + round(best)
                    + " < threshold " + threshold + ").");
            return new Result(originalQuery, normalized, queries, false, round(best), List.of(), warnings,
                    millisSince(start));
        }

        List<Document> fused = fuse(perQuery, props.retrieval().topK()).stream()
            .filter(d -> score(d) >= threshold)
            .toList();
        List<Document> top = options.rerank() ? reranker.rerank(normalized, fused, props.retrieval().finalK())
                : fused.subList(0, Math.min(props.retrieval().finalK(), fused.size()));
        List<Passage> passages = stitcher.stitch(normalized, top);
        long ms = millisSince(start);
        log.info("Search done: {} queries, {} fused, {} reranked, {} passages in {} ms", queries.size(), fused.size(),
                top.size(), passages.size(), ms);
        return new Result(originalQuery, normalized, queries, true, round(best), passages, warnings, ms);
    }

    private List<Document> vectorSearch(String query, Filter.Expression expression) {
        SearchRequest.Builder req = SearchRequest.builder()
            .query(query)
            .topK(props.retrieval().topK())
            .similarityThreshold(0.0); // the threshold is applied after fusion so a reranker can still see borderline hits
        if (expression != null) {
            req.filterExpression(expression);
        }
        return vectorStore.similaritySearch(req.build());
    }

    /** Reciprocal rank fusion: documents ranked high in several query variants rise to the top. */
    static List<Document> fuse(List<List<Document>> rankings, int limit) {
        Map<String, Double> rrf = new LinkedHashMap<>();
        Map<String, Document> byId = new LinkedHashMap<>();
        for (List<Document> ranking : rankings) {
            for (int rank = 0; rank < ranking.size(); rank++) {
                Document d = ranking.get(rank);
                rrf.merge(d.getId(), 1.0 / (RRF_K + rank + 1), Double::sum);
                byId.merge(d.getId(), d, (a, b) -> score(a) >= score(b) ? a : b);
            }
        }
        return rrf.entrySet().stream()
            .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
            .limit(limit)
            .map(e -> byId.get(e.getKey()))
            .toList();
    }

    private static double score(Document d) {
        return d.getScore() == null ? 0.0 : d.getScore();
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    private static long millisSince(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
