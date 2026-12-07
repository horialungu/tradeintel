package com.gti.rag.ingest;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;

/** Extracts text from PDF (one entry per page) and DOCX/TXT (a single entry, no page). */
@Component
public class DocumentExtractor {

    /** page is null when the format has no pages. */
    public record PageText(Integer page, String text) {
    }

    public List<PageText> extract(byte[] content, String filename, String extension) {
        ByteArrayResource resource = new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
        List<PageText> out = new ArrayList<>();
        try {
            if ("pdf".equals(extension)) {
                extractPdf(content, out);
            }
            else {
                for (Document d : new TikaDocumentReader(resource).get()) {
                    addIfText(out, null, d.getText());
                }
            }
        }
        catch (RuntimeException ex) {
            throw new IllegalArgumentException("Text extraction failed for '" + filename + "': " + ex.getMessage(), ex);
        }
        if (out.isEmpty()) {
            throw new IllegalArgumentException("No extractable text found in '" + filename
                    + "' (a scanned PDF needs OCR, which is not supported)");
        }
        return out;
    }

    /**
     * One entry per page, text in content-stream (reading) order. Layout-based extraction, as used by Spring AI's
     * PagePdfDocumentReader, interleaves the lines of multi-column pages, so it is deliberately not used here.
     */
    private static void extractPdf(byte[] content, List<PageText> out) {
        try (PDDocument doc = Loader.loadPDF(content)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(false);
            for (int page = 1; page <= doc.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                addIfText(out, page, stripper.getText(doc));
            }
        }
        catch (IOException ex) {
            throw new IllegalArgumentException("Not a readable PDF: " + ex.getMessage(), ex);
        }
    }

    private static void addIfText(List<PageText> out, Integer page, String text) {
        if (text != null && !text.isBlank()) {
            out.add(new PageText(page, text));
        }
    }
}
