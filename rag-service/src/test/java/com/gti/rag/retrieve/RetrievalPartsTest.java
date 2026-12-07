package com.gti.rag.retrieve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

class RetrievalPartsTest {

    private static Document doc(String id, double score) {
        return Document.builder().id(id).text("text " + id).metadata(Map.of("k", "v")).score(score).build();
    }

    // --- filters -------------------------------------------------------------------------------------------

    @Test
    void emptyFilterGivesNoExpression() {
        assertThat(SearchFilters.none().toExpression()).isNull();
        assertThat(new SearchFilters(" ", null, "", null).toExpression()).isNull();
    }

    @Test
    void multipleFieldsBuildOneExpression() {
        assertThat(new SearchFilters("Copper", null, "Chile", 2020).toExpression()).isNotNull();
    }

    @Test
    void injectionAttemptsAreRejectedWithTheListOfValidFields() {
        assertThatThrownBy(() -> new SearchFilters("copper' || 1==1 //", null, null, null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("commodity")
            .hasMessageContaining("Valid fields");
        assertThatThrownBy(() -> new SearchFilters(null, null, null, 1500))
            .isInstanceOf(IllegalArgumentException.class);
    }

    // --- query expansion parsing ---------------------------------------------------------------------------

    @Test
    void parsesParaphrasesAndDropsBulletsDuplicatesAndTheOriginal() {
        String raw = "1. copper price drivers\n- factors moving copper\n\ncopper price drivers\nOriginal question\n\"quoted one\"";
        assertThat(QueryExpander.parse(raw, "original question", 3))
            .containsExactly("copper price drivers", "factors moving copper", "quoted one");
    }

    @Test
    void parseToleratesNull() {
        assertThat(QueryExpander.parse(null, "q", 3)).isEmpty();
    }

    // --- rerank ordering -----------------------------------------------------------------------------------

    @Test
    void modelOrderingComesFirstAndOmittedItemsFollow() {
        List<Document> c = List.of(doc("a", .9), doc("b", .8), doc("c", .7), doc("d", .6));
        assertThat(Reranker.order("3, 1", c)).extracting(Document::getId).containsExactly("c", "a", "b", "d");
    }

    @Test
    void outOfRangeAndDuplicateNumbersAreIgnored() {
        List<Document> c = List.of(doc("a", .9), doc("b", .8));
        assertThat(Reranker.order("9, 2, 2, 0", c)).extracting(Document::getId).containsExactly("b", "a");
    }

    @Test
    void anUnusableAnswerIsAnError_soTheCallerKeepsTheOriginalOrder() {
        assertThatThrownBy(() -> Reranker.order("I cannot do that", List.of(doc("a", .9))))
            .isInstanceOf(IllegalStateException.class);
    }

    // --- fusion --------------------------------------------------------------------------------------------

    @Test
    void reciprocalRankFusionPromotesDocumentsFoundByManyQueries() {
        List<Document> q1 = List.of(doc("x", .9), doc("shared", .8));
        List<Document> q2 = List.of(doc("y", .9), doc("shared", .85));
        List<Document> fused = RetrievalService.fuse(List.of(q1, q2), 10);
        assertThat(fused.get(0).getId()).isEqualTo("shared");
        assertThat(fused).hasSize(3);
    }

    @Test
    void fusionKeepsTheBestSimilarityAndHonoursTheLimit() {
        List<Document> fused = RetrievalService.fuse(
                List.of(List.of(doc("a", .5), doc("b", .4)), List.of(doc("a", .9))), 1);
        assertThat(fused).hasSize(1);
        assertThat(fused.get(0).getScore()).isEqualTo(.9);
    }

    // --- citation header -----------------------------------------------------------------------------------

    @Test
    void headerShowsSourceVersionAndPage() {
        assertThat(NeighborStitcher.header("wb.pdf", 2, 3, 3)).isEqualTo("[Source: wb.pdf, Version: 2, Page: 3]");
        assertThat(NeighborStitcher.header("wb.pdf", 2, 3, 5)).isEqualTo("[Source: wb.pdf, Version: 2, Page: 3-5]");
        assertThat(NeighborStitcher.header("notes.txt", 1, null, null)).isEqualTo("[Source: notes.txt, Version: 1]");
    }
}
