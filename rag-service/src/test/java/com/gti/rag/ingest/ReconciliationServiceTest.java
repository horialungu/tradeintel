package com.gti.rag.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.gti.rag.config.RagProperties;
import com.gti.rag.ingest.ManifestStore.Entry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReconciliationServiceTest {

    @TempDir
    Path tmp;

    ManifestStore manifest;
    QdrantAdmin qdrant = mock(QdrantAdmin.class);
    ReconciliationService service;

    @BeforeEach
    void setUp() {
        manifest = new ManifestStore(new RagProperties(null, null, null, null, null,
                tmp.resolve("m.json").toString(), "model", Map.of()));
        manifest.put(entry("doc-aaaaaaaaaaaa", 4));
        manifest.put(entry("doc-bbbbbbbbbbbb", 2));
        service = new ReconciliationService(manifest, qdrant);
    }

    private static Entry entry(String id, int chunks) {
        return new Entry(id, id + ".txt", id, "sum", 1, "2026-01-01T00:00:00Z", "model", chunks, List.of(), Map.of());
    }

    @Test
    void reportsZeroDriftWhenManifestAndVectorStoreAgree() {
        when(qdrant.count("doc-aaaaaaaaaaaa")).thenReturn(4L);
        when(qdrant.count("doc-bbbbbbbbbbbb")).thenReturn(2L);
        when(qdrant.allDocIds()).thenReturn(Set.of("doc-aaaaaaaaaaaa", "doc-bbbbbbbbbbbb"));

        ReconciliationService.Report r = service.reconcile();

        assertThat(r.zeroDrift()).isTrue();
        assertThat(r.drift()).isEmpty();
        assertThat(r.orphanDocIds()).isEmpty();
    }

    @Test
    void detectsMissingChunksAndOrphanedVectors() {
        when(qdrant.count("doc-aaaaaaaaaaaa")).thenReturn(3L);   // one chunk lost
        when(qdrant.count("doc-bbbbbbbbbbbb")).thenReturn(2L);
        when(qdrant.allDocIds()).thenReturn(Set.of("doc-aaaaaaaaaaaa", "doc-bbbbbbbbbbbb", "doc-cccccccccccc"));

        ReconciliationService.Report r = service.reconcile();

        assertThat(r.zeroDrift()).isFalse();
        assertThat(r.drift()).singleElement().satisfies(d -> {
            assertThat(d.docId()).isEqualTo("doc-aaaaaaaaaaaa");
            assertThat(d.expectedChunks()).isEqualTo(4);
            assertThat(d.actualChunks()).isEqualTo(3);
        });
        assertThat(r.orphanDocIds()).containsExactly("doc-cccccccccccc");
    }

    @Test
    void anEmptyManifestAndEmptyStoreIsClean() {
        ManifestStore empty = new ManifestStore(new RagProperties(null, null, null, null, null,
                tmp.resolve("empty.json").toString(), "model", Map.of()));
        when(qdrant.allDocIds()).thenReturn(Set.of());

        assertThat(new ReconciliationService(empty, qdrant).reconcile().zeroDrift()).isTrue();
    }
}