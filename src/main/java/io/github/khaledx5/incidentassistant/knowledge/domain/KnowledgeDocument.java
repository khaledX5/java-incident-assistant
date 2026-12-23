package io.github.khaledx5.incidentassistant.knowledge.domain;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

/**
 * A runbook or postmortem written in markdown.
 *
 * @param id stable identifier chosen by the author, such as {@code checkout-high-latency}; sending a
 *     document with the same id again replaces it
 * @param type kind of document
 * @param title human-readable title, shown when the document is cited
 * @param service the service the document is about
 * @param content markdown body
 */
public record KnowledgeDocument(String id, DocumentType type, String title, String service, String content) {

    /** Lowercase words joined by single hyphens. */
    public static final String SLUG = "[a-z0-9]+(?:-[a-z0-9]+)*+";

    /** Valid in a JSON string, but no PostgreSQL text column can hold it. */
    private static final char NUL = 0;

    private static final Pattern SLUG_PATTERN = Pattern.compile(SLUG);

    public KnowledgeDocument {
        requireSlug(id, "id");
        if (type == null) {
            throw new IllegalArgumentException("type must not be missing");
        }
        requireText(title, "title");
        requireSlug(service, "service");
        requireText(content, "content");
    }

    /**
     * Fingerprint of everything that ends up in the search index. Two versions of a document with the
     * same hash are the same version.
     */
    public String contentHash() {
        MessageDigest digest = sha256();
        for (String field : List.of(id, type.name(), title, service, content)) {
            byte[] bytes = field.getBytes(StandardCharsets.UTF_8);
            // The length keeps ("ab", "c") and ("a", "bc") apart.
            digest.update(
                    ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
            digest.update(bytes);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Every Java platform must support SHA-256", ex);
        }
    }

    private static void requireSlug(String value, String field) {
        if (value == null || !SLUG_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException(field + " must be lowercase words joined by hyphens");
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        if (value.indexOf(NUL) >= 0) {
            throw new IllegalArgumentException(field + " must not contain NUL characters");
        }
    }
}
