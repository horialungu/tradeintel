package com.gti.rag.ingest;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.gti.rag.ingest.IngestionService.Meta;
import com.gti.rag.ingest.IngestionService.Result;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Background worker (virtual threads) for large uploads, so the HTTP request returns immediately. */
@Component
public class AsyncIngestion {

    public record Status(String docId, String state, Result result, String error) {
    }

    private static final Logger log = LoggerFactory.getLogger(AsyncIngestion.class);

    private final IngestionService ingestion;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Map<String, Status> jobs = new ConcurrentHashMap<>();

    public AsyncIngestion(IngestionService ingestion) {
        this.ingestion = ingestion;
    }

    /** Validates synchronously (so bad files fail fast), then processes in the background. */
    public Status submit(String filename, byte[] content, Meta meta) {
        ingestion.validator().validate(filename, content);
        String docId = IngestionService.docId(filename);
        jobs.put(docId, new Status(docId, "PROCESSING", null, null));
        executor.submit(() -> {
            try {
                Result r = ingestion.ingest(filename, content, meta);
                jobs.put(docId, new Status(docId, "DONE", r, null));
            }
            catch (RuntimeException ex) {
                log.error("Async ingestion of {} failed: {}", filename, ex.getMessage());
                jobs.put(docId, new Status(docId, "FAILED", null, ex.getMessage()));
            }
        });
        return jobs.get(docId);
    }

    public Status status(String docId) {
        return jobs.get(docId);
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
