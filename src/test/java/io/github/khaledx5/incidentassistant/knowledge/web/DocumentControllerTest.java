package io.github.khaledx5.incidentassistant.knowledge.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentNotQueuedException;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentPublisher;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(DocumentController.class)
class DocumentControllerTest {

    private static final String VALID_BODY = """
            {"type": "RUNBOOK", "title": "Database is full", "service": "checkout", "content": "# Fix"}
            """;

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private DocumentPublisher documents;

    @Test
    void queuesAValidDocument() {
        assertThat(put("database-full", VALID_BODY)).hasStatus(HttpStatus.ACCEPTED);

        verify(documents)
                .publish(new KnowledgeDocument(
                        "database-full", DocumentType.RUNBOOK, "Database is full", "checkout", "# Fix"));
    }

    @Test
    void queuesAnAmendment() {
        assertThat(put("database-full-2", amending("database-full"))).hasStatus(HttpStatus.ACCEPTED);

        verify(documents).publish(argThat(document -> document.amends().equals(Optional.of("database-full"))));
    }

    @Test
    void queuesTheDateOfAnAmendment() {
        String body = amending("database-full").replace("}", ", \"effectiveFrom\": \"2026-06-01T02:00:00+02:00\"}");

        assertThat(put("database-full-2", body)).hasStatus(HttpStatus.ACCEPTED);

        verify(documents)
                .publish(argThat(document ->
                        document.effectiveFrom().equals(Optional.of(Instant.parse("2026-06-01T00:00:00Z")))));
    }

    @Test
    void rejectsADateWithoutAnAmendedDocument() {
        String body = VALID_BODY.replace("}", ", \"effectiveFrom\": \"2026-06-01T00:00:00Z\"}");

        assertThat(put("database-full", body))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyText()
                .contains("only possible together with amends");
        verifyNoInteractions(documents);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Not_A_Slug", ""})
    void rejectsAnInvalidIdOfTheAmendedDocument(String amends) {
        assertThat(put("database-full", amending(amends)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.errors[*].field")
                .asArray()
                .containsExactly("amends");
        verifyNoInteractions(documents);
    }

    @Test
    void rejectsADocumentThatAmendsItself() {
        assertThat(put("database-full", amending("database-full")))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyText()
                .contains("cannot amend itself");
        verifyNoInteractions(documents);
    }

    @Test
    void listsEveryInvalidField() {
        MvcTestResult result = put("Not_A_Slug", """
                {"title": " ", "service": "Checkout API", "content": "a\\u0000b"}
                """);

        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.errors[*].field")
                .asArray()
                .containsExactly("content", "id", "service", "title", "type");
        verifyNoInteractions(documents);
    }

    @ParameterizedTest
    @CsvSource({"100000, 202", "100001, 400"})
    void limitsTheContentSize(int size, int expectedStatus) {
        String body = VALID_BODY.replace("# Fix", "x".repeat(size));

        assertThat(put("database-full", body)).hasStatus(expectedStatus);
    }

    @Test
    void rejectsAnUnknownType() {
        assertThat(put("database-full", VALID_BODY.replace("RUNBOOK", "NOVEL"))).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(documents);
    }

    @Test
    void asksTheClientToRetryWhenTheQueueIsDown() {
        willThrow(new DocumentNotQueuedException("database-full", new IllegalStateException("broker-1 is down")))
                .given(documents)
                .publish(any());

        MvcTestResult result = put("database-full", VALID_BODY);

        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(result).bodyText().contains("Send it again").doesNotContain("broker-1");
    }

    @Test
    void hidesTheDetailsOfUnexpectedErrors() {
        willThrow(new IllegalStateException("secret detail")).given(documents).publish(any());

        MvcTestResult result = put("database-full", VALID_BODY);

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result).bodyText().doesNotContain("secret detail");
    }

    private static String amending(String id) {
        return VALID_BODY.replace("}", ", \"amends\": \"" + id + "\"}");
    }

    private MvcTestResult put(String id, String body) {
        return mvc.put()
                .uri("/api/v1/documents/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
