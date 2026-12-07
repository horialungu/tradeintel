package com.gti.rag.ingest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import com.gti.rag.config.RagProperties;
import com.gti.rag.ingest.DocumentExtractor.PageText;
import com.gti.rag.ingest.ManifestStore.Entry;
import com.gti.rag.ingest.TextChunker.Chunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class IngestionService {

    /** Optional descriptive metadata. Used later as retrieval filters. */
    public record Meta(String title, String commodity, String category, String country, String sourceName,
            Integer publicationYear) {
    }

    public record Result(String docId, String status, int version, int chunks, String message) {
    }

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);
    private static final Pattern SAFE_VALUE = Pattern.compile("[\\p{L}\\p{N} .,&()'\\-_/]{1,120}");

    private final VectorStore vectorStore;
    private final ManifestStore manifest;
    private final DocumentExtractor extractor;
    private final RagProperties props;
    private final TextChunker chunker;
    private final UploadValidator validator;
    private final Path uploadsDir;

    public IngestionService(VectorStore vectorStore, ManifestStore manifest, DocumentExtractor extractor,
            RagProperties props, @Value("${app.rag.uploads-path:./data/uploads}") String uploadsPath) {
        this.uploadsDir = Path.of(uploadsPath);
        this.vectorStore = vectorStore;
        this.manifest = manifest;
        this.extractor = extractor;
        this.props = props;
        this.chunker = new TextChunker(props.chunking().sizeWords(), props.chunking().overlapWords());
        this.validator = new UploadValidator(props.upload().maxMb());
    }

    public UploadValidator validator() {
        return validator;
    }

    /**
     * Idempotent: the same file content is skipped. A changed file is indexed first and only then are the old
     * chunks removed, so a failure while embedding leaves the previous version untouched and searchable.
     */
    public synchronized Result ingest(String filename, byte[] content, Meta meta) {
        return ingest(filename, content, meta, false);
    }

    /**
     * @param force re-embed even if the checksum is unchanged (used by re-index); the version is then kept.
     */
    synchronized Result ingest(String filename, byte[] content, Meta meta, boolean force) {
        String ext = validator.validate(filename, content);
        validateMeta(meta);
        String checksum = sha256(content);
        String docId = docId(filename);

        Entry existing = manifest.find(docId).orElse(null);
        if (!force && existing != null && existing.checksum().equals(checksum)) {
            log.info("Skipping {}: unchanged (checksum {})", filename, checksum.substring(0, 12));
            if (!Files.exists(storedPath(docId, ext))) {
                store(docId, ext, content); // documents indexed before originals were kept can still be re-indexed
            }
            return new Result(docId, "SKIPPED_UNCHANGED", existing.version(), existing.chunkCount(),
                    "File is unchanged, nothing to do");
        }

        int version = existing == null ? 1 : (force ? existing.version() : existing.version() + 1);
        List<Document> chunks = buildChunks(filename, ext, content, docId, checksum, version, meta);
        List<String> newIds = chunks.stream().map(Document::getId).toList();
        try {
            vectorStore.add(chunks);
        }
        catch (RuntimeException ex) {
            log.error("Embedding/indexing failed for {}; previous version kept: {}", filename, ex.getMessage());
            safeDelete(newIds);
            throw new IllegalStateException("Indexing failed, the previous version (if any) was kept: "
                    + ex.getMessage(), ex);
        }
        if (existing != null) {
            // Chunk ids are derived from doc_id + checksum + index, so a forced re-embed reuses the same ids.
            List<String> stale = new ArrayList<>(existing.chunkIds());
            stale.removeAll(newIds);
            safeDelete(stale);
        }
        store(docId, ext, content);
        Map<String, String> md = new LinkedHashMap<>();
        put(md, "commodity", meta.commodity());
        put(md, "category", meta.category());
        put(md, "country", meta.country());
        put(md, "sourceName", meta.sourceName());
        put(md, "publicationYear", meta.publicationYear() == null ? null : meta.publicationYear().toString());
        manifest.put(new Entry(docId, filename, titleOf(meta, filename), checksum, version, Instant.now().toString(),
                props.embeddingModel(), chunks.size(), newIds, md));
        log.info("Ingested {} as {} v{} with {} chunks", filename, docId, version, chunks.size());
        String status = existing == null ? "INGESTED" : (force ? "REINDEXED" : "UPDATED");
        return new Result(docId, status, version, chunks.size(),
                existing == null ? "Indexed" : (force ? "Re-embedded with " + props.embeddingModel()
                        : "Replaced the previous version"));
    }

    public record ReindexReport(int considered, int reindexed, List<String> failures) {
    }

    /**
     * Re-embeds stored documents with the currently configured embedding model. Without force only documents whose
     * manifest entry names a different model are processed. When the new model has another vector size, point
     * QDRANT_COLLECTION to a new collection first (see README), then call this.
     */
    public synchronized ReindexReport reindex(boolean force) {
        int considered = 0, done = 0;
        List<String> failures = new ArrayList<>();
        for (Entry e : manifest.all()) {
            if (!force && props.embeddingModel().equals(e.embeddingModel())) {
                continue;
            }
            considered++;
            try {
                byte[] content = Files.readAllBytes(storedPath(e.docId(), extensionOf(e.fileName())));
                Map<String, String> m = e.metadata();
                Meta meta = new Meta(e.title(), m.get("commodity"), m.get("category"), m.get("country"),
                        m.get("sourceName"), m.get("publicationYear") == null ? null
                                : Integer.valueOf(m.get("publicationYear")));
                ingest(e.fileName(), content, meta, true);
                done++;
            }
            catch (IOException | RuntimeException ex) {
                log.error("Re-index of {} failed: {}", e.fileName(), ex.getMessage());
                failures.add(e.fileName() + ": " + ex.getMessage());
            }
        }
        return new ReindexReport(considered, done, failures);
    }

    private void store(String docId, String ext, byte[] content) {
        try {
            Files.createDirectories(uploadsDir);
            Files.write(storedPath(docId, ext), content);
        }
        catch (IOException ex) {
            log.warn("Could not keep a copy of the original for re-indexing: {}", ex.getMessage());
        }
    }

    private Path storedPath(String docId, String ext) {
        return uploadsDir.resolve(docId + "." + ext);
    }

    private static String extensionOf(String filename) {
        return filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    /** Removes every chunk of the document, then sweeps for any leftover vectors with the same doc_id. */
    public synchronized String delete(String docId) {
        Entry entry = manifest.find(docId).orElse(null);
        if (entry == null) {
            return "No document with id '" + docId + "' (nothing deleted)";
        }
        safeDelete(entry.chunkIds());
        try {
            vectorStore.delete(new FilterExpressionBuilder().eq("doc_id", docId).build());
        }
        catch (RuntimeException ex) {
            log.warn("Orphan sweep for {} failed: {}", docId, ex.getMessage());
        }
        manifest.remove(docId);
        try {
            Files.deleteIfExists(storedPath(docId, extensionOf(entry.fileName())));
        }
        catch (IOException ex) {
            log.warn("Could not remove stored original of {}: {}", docId, ex.getMessage());
        }
        return "Deleted " + entry.chunkCount() + " chunks of '" + entry.fileName() + "'";
    }

    public List<Entry> list() {
        return manifest.all();
    }

    private List<Document> buildChunks(String filename, String ext, byte[] content, String docId, String checksum,
            int version, Meta meta) {
        List<PageText> pages = extractor.extract(content, filename, ext);
        List<Document> out = new ArrayList<>();
        int index = 0;
        for (PageText page : pages) {
            for (Chunk c : chunker.chunk(page.text())) {
                Map<String, Object> md = new HashMap<>();
                md.put("doc_id", docId);
                md.put("title", titleOf(meta, filename));
                md.put("source", filename);
                md.put("chunk_index", index);
                md.put("version", version);
                md.put("checksum", checksum);
                md.put("overlap_prefix", c.overlapPrefixChars());
                md.put("ingested_at", Instant.now().toString());
                if (page.page() != null) {
                    md.put("page", page.page());
                }
                putObj(md, "commodity", meta.commodity());
                putObj(md, "category", meta.category());
                putObj(md, "country", meta.country());
                putObj(md, "source_name", meta.sourceName());
                if (meta.publicationYear() != null) {
                    md.put("publication_year", meta.publicationYear());
                }
                String id = UUID.nameUUIDFromBytes((docId + ":" + checksum + ":" + index)
                    .getBytes(StandardCharsets.UTF_8)).toString();
                out.add(Document.builder().id(id).text(c.text()).metadata(md).build());
                index++;
            }
        }
        return out;
    }

    private void safeDelete(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        try {
            vectorStore.delete(ids);
        }
        catch (RuntimeException ex) {
            log.warn("Could not delete {} chunk ids: {}", ids.size(), ex.getMessage());
        }
    }

    private static void validateMeta(Meta m) {
        for (String v : new String[] { m.title(), m.commodity(), m.category(), m.country(), m.sourceName() }) {
            if (v != null && !v.isBlank() && !SAFE_VALUE.matcher(v).matches()) {
                throw new IllegalArgumentException("Invalid metadata value '" + v
                        + "': use letters, digits and basic punctuation only (max 120 characters)");
            }
        }
        if (m.publicationYear() != null && (m.publicationYear() < 1900 || m.publicationYear() > 2100)) {
            throw new IllegalArgumentException("publicationYear must be between 1900 and 2100");
        }
    }

    private static String titleOf(Meta m, String filename) {
        return (m.title() != null && !m.title().isBlank()) ? m.title().strip() : filename;
    }

    private static void put(Map<String, String> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value.strip());
        }
    }

    private static void putObj(Map<String, Object> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value.strip().toLowerCase(Locale.ROOT));
        }
    }

    static String docId(String filename) {
        return "doc-" + sha256(filename.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)).substring(0, 12);
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        }
        catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
