package com.gti.rag.ingest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Structure-aware chunker. Paragraphs are packed into chunks of at most {@code sizeWords} words;
 * a paragraph longer than that is split on word boundaries. Every chunk after the first starts with
 * the last {@code overlapWords} words of the previous chunk, and records how many characters of its
 * text are that repeated prefix so the overlap can be removed again when chunks are stitched.
 */
public final class TextChunker {

    public record Chunk(String text, int overlapPrefixChars) {
    }

    private final int sizeWords;
    private final int overlapWords;

    public TextChunker(int sizeWords, int overlapWords) {
        if (sizeWords < 10) {
            throw new IllegalArgumentException("chunk size must be at least 10 words");
        }
        if (overlapWords < 0 || overlapWords >= sizeWords) {
            throw new IllegalArgumentException("overlap must be >= 0 and smaller than the chunk size");
        }
        this.sizeWords = sizeWords;
        this.overlapWords = overlapWords;
    }

    public List<Chunk> chunk(String text) {
        List<String> bodies = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int currentWords = 0;
        for (String paragraph : text.replace("\r\n", "\n").split("\n\\s*\n")) {
            String p = paragraph.strip().replaceAll("[ \\t]+", " ");
            if (p.isEmpty()) {
                continue;
            }
            for (String piece : splitLong(p)) {
                int w = wordCount(piece);
                if (currentWords > 0 && currentWords + w > sizeWords) {
                    bodies.add(current.toString());
                    current.setLength(0);
                    currentWords = 0;
                }
                if (current.length() > 0) {
                    current.append("\n\n");
                }
                current.append(piece);
                currentWords += w;
            }
        }
        if (currentWords > 0) {
            bodies.add(current.toString());
        }

        List<Chunk> chunks = new ArrayList<>();
        String previous = null;
        for (String body : bodies) {
            if (previous == null || overlapWords == 0) {
                chunks.add(new Chunk(body, 0));
            }
            else {
                String prefix = lastWords(previous, overlapWords) + " ";
                chunks.add(new Chunk(prefix + body, prefix.length()));
            }
            previous = body;
        }
        return chunks;
    }

    private List<String> splitLong(String paragraph) {
        String[] words = paragraph.split("\\s+");
        if (words.length <= sizeWords) {
            return List.of(paragraph);
        }
        List<String> pieces = new ArrayList<>();
        for (int i = 0; i < words.length; i += sizeWords) {
            pieces.add(String.join(" ", Arrays.copyOfRange(words, i, Math.min(words.length, i + sizeWords))));
        }
        return pieces;
    }

    private static int wordCount(String s) {
        return s.isBlank() ? 0 : s.trim().split("\\s+").length;
    }

    private static String lastWords(String s, int n) {
        String[] words = s.trim().split("\\s+");
        return String.join(" ", Arrays.copyOfRange(words, Math.max(0, words.length - n), words.length));
    }
}
