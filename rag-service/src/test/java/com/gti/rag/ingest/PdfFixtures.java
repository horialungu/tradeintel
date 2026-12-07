package com.gti.rag.ingest;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Builds small real PDFs for tests: a table, and a two-column page. */
final class PdfFixtures {

    static final List<String> LEFT_COLUMN = List.of(
            "Grain markets respond strongly to weather.",
            "A poor harvest in a major exporting country",
            "reduces supply and usually lifts wheat and",
            "corn prices in the following months.");
    static final List<String> RIGHT_COLUMN = List.of(
            "Metal markets depend on industrial demand.",
            "Growth in construction and electrification",
            "raises copper and aluminum consumption and",
            "supports their reference prices.");

    private PdfFixtures() {
    }

    static byte[] twoColumn() throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                line(cs, font, 16, 50, 780, "Quarterly commodity market review");
                column(cs, font, 50, 740, LEFT_COLUMN);
                column(cs, font, 310, 740, RIGHT_COLUMN);
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    static byte[] table() throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            String[][] rows = { { "Commodity", "HS heading", "Typical unit", "Quote currency" },
                    { "Copper", "7403", "metric ton", "USD" }, { "Gold", "7108", "troy ounce", "USD" },
                    { "Wheat", "1001", "metric ton", "USD" }, { "Crude oil", "2709", "barrel", "USD" },
                    { "Natural gas", "2711", "MMBtu", "USD" } };
            float[] x = { 50, 190, 300, 430 };
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                line(cs, bold, 16, 50, 780, "Reference units for traded commodities");
                line(cs, font, 11, 50, 755, "The table lists the customs heading and the usual pricing unit.");
                float y = 720;
                for (int r = 0; r < rows.length; r++) {
                    for (int c = 0; c < 4; c++) {
                        line(cs, r == 0 ? bold : font, 11, x[c], y, rows[r][c]);
                    }
                    cs.moveTo(45, y - 5);
                    cs.lineTo(540, y - 5);
                    cs.stroke();
                    y -= 22;
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static void column(PDPageContentStream cs, PDType1Font font, float x, float y, List<String> lines)
            throws IOException {
        for (String l : lines) {
            line(cs, font, 11, x, y, l);
            y -= 16;
        }
    }

    private static void line(PDPageContentStream cs, PDType1Font font, float size, float x, float y, String text)
            throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }
}