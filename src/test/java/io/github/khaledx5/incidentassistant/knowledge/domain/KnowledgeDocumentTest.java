package io.github.khaledx5.incidentassistant.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;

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

    private static KnowledgeDocument document(String id, String service, String content) {
        return new KnowledgeDocument(id, DocumentType.RUNBOOK, "Title", service, content);
    }
}
