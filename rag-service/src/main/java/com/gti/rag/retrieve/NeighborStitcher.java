package com.gti.rag.retrieve;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.gti.rag.config.RagProperties;
import com.gti.rag.retrieve.Retrieval.Passage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Component;

/**
 * Pulls the chunks next to each hit (by chunk_index, inside the same document only), merges consecutive
 * chunks into one passage with the repeated overlap removed, and stops at a token budget.
 */
@Component
public class NeighborStitcher {

    private static final Logger log = LoggerFactory.getLogger(NeighborStitcher.class);

    private final VectorStore vectorStore;
    private final RagProperties props;

    public NeighborStitcher(VectorStore vectorStore, RagProperties props) {
        this.vectorStore = vectorStore;
        this.props = props;
    }

    public List<Passage> stitch(String query, List<Document> hits) {
        int radius = props.retrieval().stitchRadius();
        // docId -> (chunk_index -> document), insertion order follows the ranking of the hits
        Map<String, TreeMap<Integer, Document>> pool = new LinkedHashMap<>();
        Map<String, Double> bestScore = new LinkedHashMap<>();
        for (Document hit : hits) {
            String docId = str(hit.getMetadata().get("doc_id"));
            Integer idx = intOf(hit.getMetadata().get("chunk_index"));
            if (docId == null || idx == null) {
                continue; // cannot locate neighbours without coordinates
            }
            TreeMap<Integer, Document> docChunks = pool.computeIfAbsent(docId, k -> new TreeMap<>());
            docChunks.put(idx, hit);
            bestScore.merge(docId + "#" + idx, hit.getScore() == null ? 0.0 : hit.getScore(), Math::max);
            if (radius > 0) {
                for (Document n : neighbours(query, docId, Math.max(0, idx - radius), idx + radius)) {
                    Integer ni = intOf(n.getMetadata().get("chunk_index"));
                    if (ni != null) {
                        docChunks.putIfAbsent(ni, n);
                    }
                }
            }
        }

        List<Passage> passages = new ArrayList<>();
        for (Map.Entry<String, TreeMap<Integer, Document>> e : pool.entrySet()) {
            passages.addAll(runs(e.getKey(), e.getValue(), bestScore));
        }
        passages.sort((a, b) -> Double.compare(b.score(), a.score()));
        return withinBudget(passages);
    }

    private List<Document> neighbours(String query, String docId, int lo, int hi) {
        try {
            FilterExpressionBuilder b = new FilterExpressionBuilder();
            return vectorStore.similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(hi - lo + 1)
                .similarityThreshold(0.0)
                .filterExpression(b.and(b.eq("doc_id", docId),
                        b.and(b.gte("chunk_index", lo), b.lte("chunk_index", hi))).build())
                .build());
        }
        catch (RuntimeException ex) {
            log.warn("Neighbour lookup failed for {} [{}..{}], using the hit alone: {}", docId, lo, hi,
                    ex.getMessage());
            return List.of();
        }
    }

    /** Splits a document's chunks into runs of consecutive indices and merges each run into one passage. */
    private List<Passage> runs(String docId, TreeMap<Integer, Document> chunks, Map<String, Double> bestScore) {
        List<Passage> out = new ArrayList<>();
        List<Document> run = new ArrayList<>();
        Integer prev = null;
        for (Map.Entry<Integer, Document> e : chunks.entrySet()) {
            if (prev != null && e.getKey() != prev + 1) {
                out.add(merge(docId, run, bestScore));
                run = new ArrayList<>();
            }
            run.add(e.getValue());
            prev = e.getKey();
        }
        if (!run.isEmpty()) {
            out.add(merge(docId, run, bestScore));
        }
        return out;
    }

    private Passage merge(String docId, List<Document> run, Map<String, Double> bestScore) {
        StringBuilder text = new StringBuilder();
        double score = 0.0;
        Integer pageFrom = null;
        Integer pageTo = null;
        int first = intOf(run.get(0).getMetadata().get("chunk_index"));
        int last = first;
        for (int i = 0; i < run.size(); i++) {
            Document d = run.get(i);
            Map<String, Object> md = d.getMetadata();
            String t = d.getText();
            if (i > 0) {
                Integer overlap = intOf(md.get("overlap_prefix"));
                t = (overlap != null && overlap > 0 && overlap < t.length()) ? t.substring(overlap) : t;
                text.append("\n\n");
            }
            text.append(t);
            last = intOf(md.get("chunk_index"));
            score = Math.max(score, bestScore.getOrDefault(docId + "#" + last, 0.0));
            Integer page = intOf(md.get("page"));
            if (page != null) {
                pageFrom = pageFrom == null ? page : Math.min(pageFrom, page);
                pageTo = pageTo == null ? page : Math.max(pageTo, page);
            }
        }
        Map<String, Object> md = run.get(0).getMetadata();
        String source = str(md.get("source"));
        Integer version = intOf(md.get("version"));
        String title = str(md.get("title"));
        return new Passage(docId, title != null ? title : source, source, version, pageFrom, pageTo, first, last,
                score, header(source, version, pageFrom, pageTo), text.toString());
    }

    static String header(String source, Integer version, Integer pageFrom, Integer pageTo) {
        StringBuilder h = new StringBuilder("[Source: ").append(source);
        if (version != null) {
            h.append(", Version: ").append(version);
        }
        if (pageFrom != null) {
            h.append(", Page: ").append(pageFrom.equals(pageTo) ? pageFrom.toString() : pageFrom + "-" + pageTo);
        }
        return h.append(']').toString();
    }

    private List<Passage> withinBudget(List<Passage> passages) {
        int budgetChars = props.retrieval().stitchTokenBudget() * 4; // rough: 4 characters per token
        List<Passage> out = new ArrayList<>();
        int used = 0;
        for (Passage p : passages) {
            if (!out.isEmpty() && used + p.text().length() > budgetChars) {
                break;
            }
            out.add(p);
            used += p.text().length();
        }
        return out;
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static Integer intOf(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof Number n) {
            return n.intValue();
        }
        try {
            return (int) Double.parseDouble(o.toString().trim());
        }
        catch (NumberFormatException ex) {
            return null;
        }
    }
}
