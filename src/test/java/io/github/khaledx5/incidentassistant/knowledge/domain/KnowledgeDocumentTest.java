package io.github.khaledx5.incidentassistant.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class KnowledgeDocumentTest {

    @ParameterizedTest
    @ValueSource(strings = {"checkout", "checkout-high-latency", "s3-5xx"})
    void acceptsSlugIds(String id) {
        assertThatNoException().isThrownBy(() -> document(id, "checkout", "text"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "Checkout", "-checkout", "checkout-", "a--b", "a b", "../secrets"})
    void rejectsOtherIds(String id) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> document(id, "checkout", "text"))
                .withMessageStartingWith("id ");
    }

    @Test
    void rejectsAnInvalidService() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> document("checkout", "Checkout API", "text"))
                .withMessageStartingWith("service ");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " \n"})
    void rejectsBlankContent(String content) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> document("checkout", "checkout", content))
                .withMessageStartingWith("content ");
    }

    @Test
    void rejectsNulCharacters() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> document("checkout", "checkout", "text" + (char) 0))
                .withMessageContaining("NUL");
    }

    /** Must be the same exception as for every other field: it is the one that is never retried. */
    @Test
    void rejectsAMissingType() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new KnowledgeDocument("checkout", null, "Title", "checkout", "text"))
                .withMessageStartingWith("type ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Not A Slug", "checkout"})
    void rejectsAnInvalidOrItsOwnIdAsTheAmendedDocument(String amends) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> amendment("checkout", amends))
                .withMessageStartingWith("amends ");
    }

    @Test
    void onlyAnAmendmentHasADate() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new KnowledgeDocument(
                        "a",
                        DocumentType.RUNBOOK,
                        "Title",
                        "checkout",
                        "text",
                        Optional.empty(),
                        Optional.of(Instant.EPOCH)))
                .withMessageStartingWith("effectiveFrom ");
    }

    /** Another hash would index every stored document again. */
    @Test
    void keepsTheHashThatDocumentsHadBeforeAmendmentsExisted() {
        assertThat(document("a", "checkout", "text").contentHash())
                .isEqualTo("fb0ad8e1f8c2b5f6a9ee271c5868923da4cf21be414b5630f596e93e76837239");
    }

    @Test
    void hashesEqualVersionsEqually() {
        assertThat(document("a", "checkout", "text").contentHash())
                .isEqualTo(document("a", "checkout", "text").contentHash())
                .matches("[0-9a-f]{64}");
    }

    @Test
    void hashesChangeWithEveryField() {
        List<KnowledgeDocument> versions = List.of(
                new KnowledgeDocument("a", DocumentType.RUNBOOK, "Title", "checkout", "text"),
                new KnowledgeDocument("b", DocumentType.RUNBOOK, "Title", "checkout", "text"),
                new KnowledgeDocument("a", DocumentType.POSTMORTEM, "Title", "checkout", "text"),
                new KnowledgeDocument("a", DocumentType.RUNBOOK, "Titl", "echeckout", "text"),
                new KnowledgeDocument("a", DocumentType.RUNBOOK, "Title", "checkout", "text."),
                amendment("a", "b"),
                amendment("a", "c"),
                amendment("a", "c", "2026-06-01T00:00:00Z"),
                amendment("a", "c", "2026-07-01T00:00:00Z"));

        assertThat(versions).extracting(KnowledgeDocument::contentHash).doesNotHaveDuplicates();
    }

    private static KnowledgeDocument amendment(String id, String amends) {
        return new KnowledgeDocument(
                id, DocumentType.RUNBOOK, "Title", "checkout", "text", Optional.of(amends), Optional.empty());
    }

    private static KnowledgeDocument amendment(String id, String amends, String effectiveFrom) {
        return new KnowledgeDocument(
                id,
                DocumentType.RUNBOOK,
                "Title",
                "checkout",
                "text",
                Optional.of(amends),
                Optional.of(Instant.parse(effectiveFrom)));
    }

    private static KnowledgeDocument document(String id, String service, String content) {
        return new KnowledgeDocument(id, DocumentType.RUNBOOK, "Title", service, content);
    }
}
