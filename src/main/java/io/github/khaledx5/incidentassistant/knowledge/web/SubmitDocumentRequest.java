package io.github.khaledx5.incidentassistant.knowledge.web;

import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Optional;

/**
 * Body of {@code PUT /api/v1/documents/{id}}.
 *
 * <p>The content limit keeps a document well under Kafka's default message size of 1 MB, even when
 * every character needs several bytes.
 *
 * @param amends id of the document that this one changes; may be missing
 * @param effectiveFrom from when that change is valid; may be missing
 */
record SubmitDocumentRequest(
        @NotNull DocumentType type,

        @NotBlank @Size(max = 200) @Pattern(regexp = NO_NUL, message = NUL_MESSAGE)
        String title,

        @NotNull @Size(max = 100) @Pattern(regexp = KnowledgeDocument.SLUG, message = SLUG_MESSAGE)
        String service,

        @NotBlank @Size(max = 100_000) @Pattern(regexp = NO_NUL, message = NUL_MESSAGE)
        String content,

        @Size(max = 100) @Pattern(regexp = KnowledgeDocument.SLUG, message = SLUG_MESSAGE)
        String amends,

        Instant effectiveFrom) {

    static final String SLUG_MESSAGE = "must be lowercase words joined by hyphens";
    private static final String NO_NUL = "[^\\x00]*+";
    private static final String NUL_MESSAGE = "must not contain NUL characters";

    KnowledgeDocument toDocument(String id) {
        return new KnowledgeDocument(
                id, type, title, service, content, Optional.ofNullable(amends), Optional.ofNullable(effectiveFrom));
    }
}
