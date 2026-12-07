package com.gti.rag.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class UploadValidatorTest {

    private final UploadValidator validator = new UploadValidator(1);

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void acceptsAPdfWithTheRightSignature() {
        assertThat(validator.validate("report.pdf", bytes("%PDF-1.7 ..."))).isEqualTo("pdf");
    }

    @Test
    void acceptsDocxAndPlainText() {
        assertThat(validator.validate("a.docx", new byte[] { 'P', 'K', 3, 4, 0 })).isEqualTo("docx");
        assertThat(validator.validate("notes.TXT", bytes("hello"))).isEqualTo("txt");
    }

    @Test
    void rejectsAWrongExtension() {
        assertThatThrownBy(() -> validator.validate("run.exe", bytes("MZ")))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Unsupported file type");
    }

    @Test
    void rejectsContentThatDoesNotMatchTheExtension() {
        assertThatThrownBy(() -> validator.validate("fake.pdf", bytes("<html>not a pdf</html>")))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("does not match");
        assertThatThrownBy(() -> validator.validate("fake.txt", new byte[] { 'a', 0, 'b' }))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {
        assertThatThrownBy(() -> validator.validate("a.txt", new byte[0])).hasMessageContaining("empty");
        assertThatThrownBy(() -> validator.validate("big.txt", new byte[1024 * 1024 + 1]))
            .hasMessageContaining("maximum size");
    }

    @Test
    void rejectsPathTraversalAndOddNames() {
        assertThatThrownBy(() -> validator.validate("../../etc/passwd.txt", bytes("x")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validate("a/b.txt", bytes("x")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validate(null, bytes("x"))).isInstanceOf(IllegalArgumentException.class);
    }
}
