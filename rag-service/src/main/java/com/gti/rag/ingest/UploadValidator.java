package com.gti.rag.ingest;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates an uploaded file by name, size and content signature (not by the declared content type,
 * which the client controls).
 */
public final class UploadValidator {

    public static final Set<String> EXTENSIONS = Set.of("pdf", "docx", "txt");
    private static final Pattern SAFE_NAME = Pattern.compile("[\\w .()\\-]{1,150}");

    private final long maxBytes;

    public UploadValidator(int maxMb) {
        this.maxBytes = maxMb * 1024L * 1024L;
    }

    /** Returns the lower-case extension, or throws IllegalArgumentException with a precise reason. */
    public String validate(String filename, byte[] content) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("A file name is required");
        }
        if (!SAFE_NAME.matcher(filename).matches() || filename.contains("..")) {
            throw new IllegalArgumentException("Unsafe file name: use letters, digits, space, dot, dash, underscore");
        }
        int dot = filename.lastIndexOf('.');
        String ext = dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("Unsupported file type '" + ext + "'. Allowed: " + EXTENSIONS);
        }
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("The file is empty");
        }
        if (content.length > maxBytes) {
            throw new IllegalArgumentException("The file exceeds the maximum size of " + (maxBytes / 1024 / 1024) + " MB");
        }
        boolean ok = switch (ext) {
            case "pdf" -> startsWith(content, '%', 'P', 'D', 'F', '-');
            case "docx" -> startsWith(content, 'P', 'K', 0x03, 0x04);
            default -> noNulBytes(content);
        };
        if (!ok) {
            throw new IllegalArgumentException("The file content does not match its '." + ext + "' extension");
        }
        return ext;
    }

    private static boolean startsWith(byte[] c, int... sig) {
        if (c.length < sig.length) {
            return false;
        }
        for (int i = 0; i < sig.length; i++) {
            if ((c[i] & 0xFF) != sig[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean noNulBytes(byte[] c) {
        int n = Math.min(c.length, 8192);
        for (int i = 0; i < n; i++) {
            if (c[i] == 0) {
                return false;
            }
        }
        return true;
    }
}
