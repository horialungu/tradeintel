package com.gti.rag.eval;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.gti.rag.retrieve.Retrieval;
import com.gti.rag.retrieve.RetrievalService;
import com.gti.rag.retrieve.RetrievalService.Options;
import com.gti.rag.retrieve.SearchFilters;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the golden question set through the retrieval pipeline and reports recall@k, MRR and how well
 * out-of-scope questions are refused. The golden set expects the files in sample-docs/ to be indexed.
 */
@Service
public class EvaluationService {

    public record GoldenItem(String question, String expectedSource, boolean answerable) {
    }

    public record ItemResult(String question, boolean answerable, boolean grounded, double bestScore,
            Integer rank, long latencyMs) {
    }

    public record Report(String mode, int answerableQuestions, int unanswerableQuestions, int failedQuestions, int k,
            double recallAtK, double mrr, double refusalRate, double falseRefusalRate, double avgLatencyMs,
            List<ItemResult> items) {
    }

    private final RetrievalService retrieval;
    private final List<GoldenItem> golden;
    private final long delayMs;

    public EvaluationService(RetrievalService retrieval,
            @Value("${app.rag.eval-delay-ms:3000}") long delayMs) throws IOException {
        this.retrieval = retrieval;
        this.delayMs = delayMs;
        try (InputStream in = new ClassPathResource("eval/golden-set.json").getInputStream()) {
            this.golden = JsonMapper.builder().build().readValue(in, new TypeReference<List<GoldenItem>>() {
            });
        }
    }

    /** mode: "full" (expansion + rerank) or "baseline" (plain vector search), to measure what the extras add. */
    public Report run(String mode) {
        boolean full = !"baseline".equalsIgnoreCase(mode);
        Options options = new Options(full, full);
        List<ItemResult> items = new ArrayList<>();
        double reciprocalSum = 0;
        int answerable = 0, unanswerable = 0, hits = 0, refused = 0, falseRefusals = 0, failed = 0, completed = 0;
        long totalMs = 0;
        int k = 0;
        for (GoldenItem g : golden) {
            pause();
            Retrieval.Result r;
            try {
                r = retrieval.search(g.question(), SearchFilters.none(), options);
            }
            catch (IllegalStateException ex) {
                failed++; // e.g. provider quota: leave this question out of the metrics instead of distorting them
                continue;
            }
            completed++;
            k = Math.max(k, r.passages().size());
            Integer rank = null;
            for (int i = 0; i < r.passages().size(); i++) {
                if (g.expectedSource() != null && g.expectedSource().equals(r.passages().get(i).source())) {
                    rank = i + 1;
                    break;
                }
            }
            if (g.answerable()) {
                answerable++;
                if (rank != null) {
                    hits++;
                    reciprocalSum += 1.0 / rank;
                }
                if (!r.grounded()) {
                    falseRefusals++;
                }
            }
            else {
                unanswerable++;
                if (!r.grounded()) {
                    refused++;
                }
            }
            totalMs += r.latencyMs();
            items.add(new ItemResult(g.question(), g.answerable(), r.grounded(), r.bestScore(), rank, r.latencyMs()));
        }
        return new Report(full ? "full" : "baseline", answerable, unanswerable, failed, k, ratio(hits, answerable),
                ratio(reciprocalSum, answerable), ratio(refused, unanswerable), ratio(falseRefusals, answerable),
                completed == 0 ? 0 : (double) totalMs / completed, items);
    }

    /** Spreads requests out so a free-tier per-minute quota is not exhausted by the evaluation itself. */
    private void pause() {
        try {
            Thread.sleep(delayMs);
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static double ratio(double a, int b) {
        return b == 0 ? 0 : Math.round(a / b * 1000.0) / 1000.0;
    }
}