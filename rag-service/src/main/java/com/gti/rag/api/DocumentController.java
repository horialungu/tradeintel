package com.gti.rag.api;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import com.gti.rag.config.RagProperties;
import com.gti.rag.ingest.AsyncIngestion;
import com.gti.rag.ingest.IngestionService;
import com.gti.rag.ingest.IngestionService.Meta;
import com.gti.rag.ingest.ManifestStore.Entry;
import com.gti.rag.ingest.QdrantAdmin;
import com.gti.rag.ingest.ReconciliationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final IngestionService ingestion;
    private final AsyncIngestion async;
    private final ReconciliationService reconciliation;
    private final QdrantAdmin qdrant;
    private final long asyncThresholdBytes;

    public DocumentController(IngestionService ingestion, AsyncIngestion async, RagProperties props,
            ReconciliationService reconciliation, QdrantAdmin qdrant) {
        this.ingestion = ingestion;
        this.async = async;
        this.reconciliation = reconciliation;
        this.qdrant = qdrant;
        this.asyncThresholdBytes = props.upload().asyncThresholdMb() * 1024L * 1024L;
    }

    /** Small files are indexed before the response; files above the threshold return 202 and run in the background. */
    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<Object> upload(@RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String title, @RequestParam(required = false) String commodity,
            @RequestParam(required = false) String category, @RequestParam(required = false) String country,
            @RequestParam(required = false) String sourceName, @RequestParam(required = false) Integer publicationYear)
            throws IOException {
        Meta meta = new Meta(title, commodity, category, country, sourceName, publicationYear);
        byte[] content = file.getBytes();
        String name = file.getOriginalFilename();
        if (content.length > asyncThresholdBytes) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(async.submit(name, content, meta));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(ingestion.ingest(name, content, meta));
    }

    @GetMapping
    public List<Entry> list() {
        return ingestion.list();
    }

    /** Manifest vs vector database: per-document chunk-count drift and orphaned vectors. zeroDrift=true is the goal. */
    @GetMapping("/reconcile")
    public ReconciliationService.Report reconcile() {
        return reconciliation.reconcile();
    }

    /** Re-embeds stored documents with the configured embedding model (all of them with force=true). */
    @PostMapping("/reindex")
    public IngestionService.ReindexReport reindex(@RequestParam(defaultValue = "false") boolean force) {
        return ingestion.reindex(force);
    }

    /** A sample of the stored chunks (text + metadata) for manual quality inspection. */
    @GetMapping("/{docId}/chunks")
    public List<Map<String, Object>> chunks(@PathVariable String docId,
            @RequestParam(defaultValue = "20") int limit) {
        if (!docId.matches("doc-[0-9a-f]{12}")) {
            throw new IllegalArgumentException("Invalid document id");
        }
        return qdrant.sample(docId, limit);
    }

    @GetMapping("/{docId}/status")
    public ResponseEntity<Object> status(@PathVariable String docId) {
        AsyncIngestion.Status s = async.status(docId);
        return s == null ? ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(Map.of("message", "No background job for " + docId)) : ResponseEntity.ok(s);
    }

    @DeleteMapping("/{docId}")
    public Map<String, String> delete(@PathVariable String docId) {
        return Map.of("message", ingestion.delete(docId));
    }
}
