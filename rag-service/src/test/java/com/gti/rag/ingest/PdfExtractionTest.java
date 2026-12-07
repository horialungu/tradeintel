package com.gti.rag.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import com.gti.rag.ingest.DocumentExtractor.PageText;
import org.junit.jupiter.api.Test;

class PdfExtractionTest {

    private final DocumentExtractor extractor = new DocumentExtractor();

    private static String normalized(String s) {
        return s.replaceAll("\\s+", " ").trim();
    }

    private String extract(byte[] pdf) {
        List<PageText> pages = extractor.extract(pdf, "fixture.pdf", "pdf");
        assertThat(pages).hasSize(1).first().extracting(PageText::page).isEqualTo(1);
        return pages.stream().map(PageText::text).collect(Collectors.joining("\n"));
    }

    @Test
    void aTablePdfKeepsEveryCellReadable() throws Exception {
        String text = normalized(extract(PdfFixtures.table()));
        for (String cell : new String[] { "Commodity", "HS heading", "7403", "7108", "troy ounce", "MMBtu",
                "Natural gas", "Quote currency" }) {
            assertThat(text).contains(cell);
        }
        // a row must stay together: the heading and its unit are on the same line of text
        assertThat(text).containsPattern("Copper\\s+7403\\s+metric ton");
        assertThat(text).containsPattern("Gold\\s+7108\\s+troy ounce");
    }

    @Test
    void aTwoColumnPdfIsNotInterleavedLineByLine() throws Exception {
        String text = normalized(extract(PdfFixtures.twoColumn()));
        String left = normalized(String.join(" ", PdfFixtures.LEFT_COLUMN));
        String right = normalized(String.join(" ", PdfFixtures.RIGHT_COLUMN));
        assertThat(text).as("left column reads as one passage").contains(left);
        assertThat(text).as("right column reads as one passage").contains(right);
    }

    @Test
    void thePdfSamplesAreWrittenForTheDemoFolder() throws Exception {
        Path dir = Path.of("target", "sample-pdfs");
        Files.createDirectories(dir);
        Files.write(dir.resolve("reference-units-table.pdf"), PdfFixtures.table());
        Files.write(dir.resolve("two-column-market-review.pdf"), PdfFixtures.twoColumn());
        assertThat(Files.size(dir.resolve("two-column-market-review.pdf"))).isGreaterThan(500);
    }

    @Test
    void aCorruptPdfGivesAClearErrorNotACrash() {
        byte[] broken = "%PDF-1.7 this is not really a pdf".getBytes();
        assertThatThrownBy(() -> extractor.extract(broken, "broken.pdf", "pdf"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("broken.pdf");
    }
}