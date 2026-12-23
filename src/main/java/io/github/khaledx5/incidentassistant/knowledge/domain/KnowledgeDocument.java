package io.github.khaledx5.incidentassistant.knowledge.domain;

import java.util.Objects;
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
        Objects.requireNonNull(type, "type");
        requireText(title, "title");
        requireSlug(service, "service");
        requireText(content, "content");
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
