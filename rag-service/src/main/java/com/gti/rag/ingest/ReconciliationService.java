package com.gti.rag.ingest;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.gti.rag.ingest.ManifestStore.Entry;
import org.springframework.stereotype.Service;

/**
 * Compares the manifest (what we say we indexed) with the vector database (what is really there).
 * Drift = a document whose chunk count differs; orphan = vectors whose doc_id is not in the manifest.
 */
@Service
public class ReconciliationService {

    public record Drift(String docId, String fileName, long expectedChunks, long actualChunks) {
    }

    public record Report(int documentsInManifest, int documentsInVectorStore, List<Drift> drift,
            List<String> orphanDocIds, boolean zeroDrift) {
    }

    private final ManifestStore manifest;
    private final QdrantAdmin qdrant;

    public ReconciliationService(ManifestStore manifest, QdrantAdmin qdrant) {
        this.manifest = manifest;
        this.qdrant = qdrant;
    }

    public Report reconcile() {
        List<Entry> entries = manifest.all();
        List<Drift> drift = new ArrayList<>();
        for (Entry e : entries) {
            long actual = qdrant.count(e.docId());
            if (actual != e.chunkCount()) {
                drift.add(new Drift(e.docId(), e.fileName(), e.chunkCount(), actual));
            }
        }
        Set<String> inStore = qdrant.allDocIds();
        Set<String> orphans = new TreeSet<>(inStore);
        entries.forEach(e -> orphans.remove(e.docId()));
        return new Report(entries.size(), inStore.size(), drift, new ArrayList<>(orphans),
                drift.isEmpty() && orphans.isEmpty());
    }
}