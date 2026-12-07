package com.gti.rag.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.gti.rag.ingest.TextChunker.Chunk;
import org.junit.jupiter.api.Test;

class TextChunkerTest {

    private static String words(String prefix, int n) {
        return IntStream.rangeClosed(1, n).mapToObj(i -> prefix + i).collect(Collectors.joining(" "));
    }

    @Test
    void shortTextIsOneChunkWithoutOverlap() {
        List<Chunk> chunks = new TextChunker(50, 10).chunk("Gold is a precious metal.\n\nIt is traded globally.");
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).overlapPrefixChars()).isZero();
        assertThat(chunks.get(0).text()).contains("Gold is a precious metal.").contains("traded globally");
    }

    @Test
    void packsParagraphsAndRespectsTheSizeLimit() {
        String text = words("a", 40) + "\n\n" + words("b", 40) + "\n\n" + words("c", 40);
        List<Chunk> chunks = new TextChunker(60, 0).chunk(text);
        assertThat(chunks).hasSize(3); // 40 + 40 would exceed 60, so each paragraph stands alone
    }

    @Test
    void consecutiveChunksRepeatTheLastWordsOfThePreviousOne() {
        String text = words("a", 40) + "\n\n" + words("b", 40);
        List<Chunk> chunks = new TextChunker(50, 5).chunk(text);
        assertThat(chunks).hasSize(2);
        Chunk second = chunks.get(1);
        assertThat(second.text()).startsWith("a36 a37 a38 a39 a40 b1");
        assertThat(second.text().substring(0, second.overlapPrefixChars())).isEqualTo("a36 a37 a38 a39 a40 ");
    }

    @Test
    void anOverlongParagraphIsSplitOnWordBoundaries() {
        List<Chunk> chunks = new TextChunker(30, 0).chunk(words("w", 100));
        assertThat(chunks).hasSize(4);
        assertThat(chunks.get(0).text().split(" ")).hasSize(30);
    }

    @Test
    void blankInputGivesNoChunks() {
        assertThat(new TextChunker(30, 5).chunk("  \n\n  ")).isEmpty();
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new TextChunker(5, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TextChunker(50, 50)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TextChunker(50, -1)).isInstanceOf(IllegalArgumentException.class);
    }
}
