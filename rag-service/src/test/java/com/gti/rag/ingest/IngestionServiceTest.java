package com.gti.rag.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.gti.rag.config.RagProperties;
import com.gti.rag.ingest.DocumentExtractor.PageText;
import com.gti.rag.ingest.IngestionService.Meta;
import com.gti.rag.ingest.IngestionService.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

class IngestionServiceTest {

    private static final Meta META = new Meta("Copper outlook", "copper", "metals", "global", "Test Source", 2024);

    @TempDir
    Path tmp;

    VectorStore store = mock(VectorStore.class);
    DocumentExtractor extractor = mock(DocumentExtractor.class);
    ManifestStore manifest;
    IngestionService service;

    @BeforeEach
    void setUp() {
        RagProperties props = new RagProperties(new RagProperties.Chunking(50, 5),
                new RagProperties.Retrieval(20, 5, 0.55, 1, 2000), new RagProperties.Expansion(true, 3, 1000),
                new RagProperties.Rerank(true, 1000), new RagProperties.Upload(1, 10),
                tmp.resolve("manifest.json").toString(), "test-embedding", Map.of());
        manifest = new ManifestStore(props);
        service = new IngestionService(store, manifest, extractor, props, tmp.resolve("uploads").toString());
        String text = IntStream.rangeClosed(1, 120).mapToObj(i -> "w" + i).collect(Collectors.joining(" "));
        when(extractor.extract(any(), any(), any())).thenReturn(List.of(new PageText(1, text)));
    }

    private static byte[] file(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void indexesANewFileAndRecordsItInTheManifest() {
        Result r = service.ingest("copper.txt", file("version one"), META);

        assertThat(r.status()).isEqualTo("INGESTED");
        assertThat(r.version()).isEqualTo(1);
        assertThat(r.chunks()).isGreaterThan(1);

        ArgumentCaptor<List<Document>> added = ArgumentCaptor.forClass(List.class);
        verify(store).add(added.capture());
        Document first = added.getValue().get(0);
        assertThat(first.getMetadata()).containsKeys("doc_id", "version", "source", "page", "chunk_index",
            "checksum").containsEntry("commodity", "copper").containsEntry("publication_year", 2024);

        ManifestStore.Entry entry = manifest.find(r.docId()).orElseThrow();
        assertThat(entry.chunkCount()).isEqualTo(r.chunks());
        assertThat(entry.embeddingModel()).isEqualTo("test-embedding");
        assertThat(entry.chunkIds()).hasSize(r.chunks());
    }

    @Test
    void reIngestingTheSameFileCreatesNoDuplicates() {
        service.ingest("copper.txt", file("same"), META);
        Result again = service.ingest("copper.txt", file("same"), META);

        assertThat(again.status()).isEqualTo("SKIPPED_UNCHANGED");
        verify(store, times(1)).add(anyList());
        assertThat(manifest.all()).hasSize(1);
    }

    @Test
    void aChangedFileIsIndexedFirstAndOnlyThenTheOldChunksAreRemoved() {
        Result v1 = service.ingest("copper.txt", file("first"), META);
        List<String> oldIds = manifest.find(v1.docId()).orElseThrow().chunkIds();

        Result v2 = service.ingest("copper.txt", file("second"), META);

        assertThat(v2.status()).isEqualTo("UPDATED");
        assertThat(v2.version()).isEqualTo(2);
        var order = inOrder(store);
        order.verify(store, times(2)).add(anyList());
        order.verify(store).delete(oldIds);
        assertThat(manifest.find(v1.docId()).orElseThrow().chunkIds()).doesNotContainAnyElementsOf(oldIds);
    }

    @Test
    void aFailureDuringIndexingLeavesThePreviousVersionIntact() {
        Result v1 = service.ingest("copper.txt", file("first"), META);
        List<String> oldIds = manifest.find(v1.docId()).orElseThrow().chunkIds();
        doThrow(new RuntimeException("embedding quota exceeded")).when(store).add(anyList());

        assertThatThrownBy(() -> service.ingest("copper.txt", file("second"), META))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("previous version");

        ManifestStore.Entry kept = manifest.find(v1.docId()).orElseThrow();
        assertThat(kept.version()).isEqualTo(1);
        assertThat(kept.chunkIds()).isEqualTo(oldIds);
        verify(store, never()).delete(oldIds);
    }

    @Test
    void deletingRemovesTheChunksAndTheManifestEntry() {
        Result r = service.ingest("copper.txt", file("x"), META);
        List<String> ids = manifest.find(r.docId()).orElseThrow().chunkIds();

        String message = service.delete(r.docId());

        assertThat(message).startsWith("Deleted");
        verify(store).delete(ids);
        verify(store).delete(any(Filter.Expression.class)); // orphan sweep by doc_id
        assertThat(manifest.find(r.docId())).isEmpty();
    }

    @Test
    void deletingAnUnknownDocumentIsSafe() {
        String message = service.delete("doc-doesnotexist");

        assertThat(message).contains("nothing deleted");
        verify(store, never()).delete(anyList());
    }

    @Test
    void invalidFilesAndMetadataAreRejectedBeforeAnyIndexing() {
        assertThatThrownBy(() -> service.ingest("evil.exe", file("MZ"), META))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.ingest("ok.txt", file("x"),
                new Meta(null, "copper\"; DROP", null, null, null, null)))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Invalid metadata");
        verify(store, never()).add(anyList());
    }

    @Test
    void theManifestSurvivesARestart() {
        Result r = service.ingest("copper.txt", file("persisted"), META);

        ManifestStore reloaded = new ManifestStore(new RagProperties(null, null, null, null, null,
                tmp.resolve("manifest.json").toString(), "m", Map.of()));

        assertThat(reloaded.find(r.docId())).isPresent();
        assertThat(reloaded.find(r.docId()).orElseThrow().checksum())
            .isEqualTo(manifest.find(r.docId()).orElseThrow().checksum());
    }

    private IngestionService serviceWithModel(String model) {
        RagProperties props = new RagProperties(new RagProperties.Chunking(50, 5),
                new RagProperties.Retrieval(20, 5, 0.55, 1, 2000), new RagProperties.Expansion(true, 3, 1000),
                new RagProperties.Rerank(true, 1000), new RagProperties.Upload(1, 10),
                tmp.resolve("manifest.json").toString(), model, Map.of());
        return new IngestionService(store, manifest, extractor, props, tmp.resolve("uploads").toString());
    }

    @Test
    void reindexReEmbedsDocumentsIndexedWithAnotherModelAndKeepsTheVersion() {
        Result r = service.ingest("copper.txt", file("original text"), META);
        List<String> ids = manifest.find(r.docId()).orElseThrow().chunkIds();

        IngestionService.ReindexReport report = serviceWithModel("new-model").reindex(false);

        assertThat(report.considered()).isEqualTo(1);
        assertThat(report.reindexed()).isEqualTo(1);
        assertThat(report.failures()).isEmpty();
        ManifestStore.Entry e = manifest.find(r.docId()).orElseThrow();
        assertThat(e.embeddingModel()).isEqualTo("new-model");
        assertThat(e.version()).isEqualTo(1);               // content did not change
        assertThat(e.chunkIds()).isEqualTo(ids);            // same deterministic ids
        verify(store, times(2)).add(anyList());
        verify(store, never()).delete(ids);                 // must not delete what was just re-written
    }

    @Test
    void reindexSkipsDocumentsAlreadyOnTheCurrentModelUnlessForced() {
        service.ingest("copper.txt", file("text"), META);

        assertThat(service.reindex(false).considered()).isZero();
        assertThat(service.reindex(true).reindexed()).isEqualTo(1);
    }

    @Test
    void reindexReportsADocumentWhoseOriginalIsGoneAndContinues() throws Exception {
        Result r = service.ingest("copper.txt", file("text"), META);
        java.nio.file.Files.delete(tmp.resolve("uploads").resolve(r.docId() + ".txt"));

        IngestionService.ReindexReport report = service.reindex(true);

        assertThat(report.reindexed()).isZero();
        assertThat(report.failures()).singleElement().asString().contains("copper.txt");
        assertThat(manifest.find(r.docId())).isPresent();   // the existing index is left untouched
    }

    @Test
    void afterAnUpdateTheChunkCountMatchesTheNewContent() {
        service.ingest("copper.txt", file("first"), META);
        Result v2 = service.ingest("copper.txt", file("second"), META);

        ArgumentCaptor<List<Document>> added = ArgumentCaptor.forClass(List.class);
        verify(store, times(2)).add(added.capture());
        int expected = added.getAllValues().get(1).size();   // chunks written for the second version

        ManifestStore.Entry e = manifest.find(v2.docId()).orElseThrow();
        assertThat(v2.chunks()).isEqualTo(expected);
        assertThat(e.chunkCount()).isEqualTo(expected);
        assertThat(e.chunkIds()).hasSize(expected);
        assertThat(manifest.all()).hasSize(1);               // the update replaced the entry, it did not add one
    }
}