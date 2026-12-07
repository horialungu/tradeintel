package com.gti.rag.ingest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.gti.rag.config.RagProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Persistent log of what was ingested: doc_id, checksum, version, timestamp, embedding model and chunk ids.
 * It is the source of truth for "is this file already indexed" and for deleting a document's chunks.
 * Stored as a JSON file written atomically (temp file + move), so a crash never leaves a half-written file.
 */
@Component
public class ManifestStore {

    public record Entry(String docId, String fileName, String title, String checksum, int version,
            String ingestedAt, String embeddingModel, int chunkCount, List<String> chunkIds,
            Map<String, String> metadata) {
    }

    private static final Logger log = LoggerFactory.getLogger(ManifestStore.class);
    private static final TypeReference<LinkedHashMap<String, Entry>> TYPE = new TypeReference<>() {
    };

    private final Path file;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public ManifestStore(RagProperties props) {
        this.file = Path.of(props.manifestPath());
        load();
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            entries.putAll(json.readValue(file.toFile(), TYPE));
            log.info("Loaded manifest with {} documents from {}", entries.size(), file);
        }
        catch (RuntimeException ex) {
            // Fail loudly rather than silently starting empty and re-ingesting everything.
            throw new IllegalStateException("Manifest " + file + " is unreadable: " + ex.getMessage(), ex);
        }
    }

    public synchronized Optional<Entry> find(String docId) {
        return Optional.ofNullable(entries.get(docId));
    }

    public synchronized List<Entry> all() {
        return new ArrayList<>(entries.values());
    }

    public synchronized void put(Entry entry) {
        entries.put(entry.docId(), entry);
        persist();
    }

    public synchronized Optional<Entry> remove(String docId) {
        Entry removed = entries.remove(docId);
        if (removed != null) {
            persist();
        }
        return Optional.ofNullable(removed);
    }

    private void persist() {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            json.writeValue(tmp.toFile(), entries);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
        catch (IOException ex) {
            throw new IllegalStateException("Could not write manifest " + file + ": " + ex.getMessage(), ex);
        }
    }
}
