package io.github.khaledx5.incidentassistant.knowledge.infrastructure.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.knowledge.application.EmbeddedChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.Chunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, PostgresKnowledgeStore.class, PostgresChunkSearch.class})
class PostgresChunkSearchIT {

    private static final int DIMENSIONS = 384;
    private static final Optional<String> ANY_SERVICE = Optional.empty();

    @Autowired
    private PostgresKnowledgeStore store;

    @Autowired
    private PostgresChunkSearch search;

    @Test
    void ordersChunksByMeaning() {
        store("checkout-db", "checkout", chunk(0, "far", 0, 1), chunk(1, "near", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "between", 1, 1));

        List<FoundChunk> found = search.byMeaning(vector(1, 0), ANY_SERVICE, 10);

        assertThat(found).extracting(FoundChunk::text).containsExactly("near", "between", "far");
        assertThat(found.getFirst().score()).isCloseTo(1, within(1e-6));
        assertThat(found.getLast().score()).isCloseTo(0, within(1e-6));
    }

    @Test
    void returnsWhatIsNeededToCiteAChunk() {
        store("checkout-db", "checkout", chunk(0, "Delete old files.", 1, 0));

        FoundChunk found = search.byMeaning(vector(1, 0), ANY_SERVICE, 1).getFirst();

        assertThat(found.id()).isPositive();
        assertThat(found.documentId()).isEqualTo("checkout-db");
        assertThat(found.title()).isEqualTo("Title of checkout-db");
        assertThat(found.section()).isEqualTo("Mitigation > Fix");
    }

    @Test
    void looksOnlyAtTheRequestedService() {
        store("checkout-db", "checkout", chunk(0, "near", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "far", 0, 1));

        assertThat(search.byMeaning(vector(1, 0), Optional.of("gateway"), 10))
                .extracting(FoundChunk::text)
                .containsExactly("far");
        assertThat(search.byMeaning(vector(1, 0), Optional.of("unknown"), 10)).isEmpty();
    }

    @Test
    void returnsNoMoreThanTheLimit() {
        store("checkout-db", "checkout", chunk(0, "near", 1, 0), chunk(1, "far", 0, 1));

        assertThat(search.byMeaning(vector(1, 0), ANY_SERVICE, 1))
                .extracting(FoundChunk::text)
                .containsExactly("near");
    }

    @Test
    void findsAnExactTokenInsideALongAlert() {
        store("checkout-db", "checkout", chunk(0, "SQLSTATE 53100 means the disk is full.", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "Renew the certificate.", 0, 1));

        assertThat(search.byWords(
                        "checkout-7f9 failed at 03:12 with SQLSTATE 53100 (attempt 3)", vector(1, 0), ANY_SERVICE, 10))
                .extracting(FoundChunk::text)
                .containsExactly("SQLSTATE 53100 means the disk is full.");
    }

    @Test
    void ranksAChunkWithMoreOfTheWordsHigher() {
        store(
                "checkout-db",
                "checkout",
                chunk(0, "The disk is slow.", 1, 0),
                chunk(1, "The disk is full of old WAL segments.", 1, 0));

        assertThat(search.byWords("disk full WAL", vector(1, 0), ANY_SERVICE, 10))
                .extracting(FoundChunk::text)
                .containsExactly("The disk is full of old WAL segments.", "The disk is slow.");
    }

    @Test
    void alsoFindsTheWordsOfTheTitleAndTheSection() {
        store("checkout-db", "checkout", chunk(0, "Restart it.", 1, 0));

        assertThat(search.byWords("title", vector(1, 0), ANY_SERVICE, 10)).hasSize(1);
        assertThat(search.byWords("mitigations", vector(1, 0), ANY_SERVICE, 10)).hasSize(1);
    }

    @Test
    void appliesTheServiceAndTheLimitToWordsToo() {
        store("checkout-db", "checkout", chunk(0, "disk one", 1, 0), chunk(1, "disk two", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "disk three", 0, 1));

        assertThat(search.byWords("disk", vector(1, 0), Optional.of("gateway"), 10))
                .extracting(FoundChunk::text)
                .containsExactly("disk three");
        assertThat(search.byWords("disk", vector(1, 0), ANY_SERVICE, 2)).hasSize(2);
    }

    @Test
    void tellsHowSimilarAChunkIsNoMatterHowItWasFound() {
        store("checkout-db", "checkout", chunk(0, "disk", 1, 1));

        double similarity = Math.sqrt(0.5);
        assertThat(search.byMeaning(vector(1, 0), ANY_SERVICE, 1).getFirst().similarity())
                .isCloseTo(similarity, within(1e-6));
        assertThat(search.byWords("disk", vector(1, 0), ANY_SERVICE, 1)
                        .getFirst()
                        .similarity())
                .isCloseTo(similarity, within(1e-6));
    }

    @Test
    void returnsTheDocumentOfAChunkInReadingOrder() {
        store(
                "checkout-db",
                "checkout",
                chunk(0, "symptoms", 0, 1),
                chunk(1, "diagnosis", 1, 1),
                chunk(2, "fix", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "other document", 1, 0));
        FoundChunk symptoms =
                search.byWords("symptoms", vector(1, 0), ANY_SERVICE, 1).getFirst();

        assertThat(search.documentOf(symptoms, vector(1, 0), 10))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "diagnosis", "fix");
    }

    @Test
    void keepsTheChunkItselfAndTheClosestOnesOfALongDocument() {
        store(
                "checkout-db",
                "checkout",
                chunk(0, "symptoms", 0, 1),
                chunk(1, "diagnosis", 1, 1),
                chunk(2, "fix", 1, 0));
        FoundChunk symptoms =
                search.byWords("symptoms", vector(1, 0), ANY_SERVICE, 1).getFirst();

        assertThat(search.documentOf(symptoms, vector(1, 0), 2))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "fix");
    }

    /** None of these may reach PostgreSQL as search operators. */
    @ParameterizedTest
    @ValueSource(strings = {"the and of", "!!! & | ()", "'; DROP TABLE knowledge_chunk; --", "a:* <-> 'b", "C:\\tmp"})
    void survivesTextWithoutUsefulWords(String text) {
        store("checkout-db", "checkout", chunk(0, "Restart it.", 1, 0));

        assertThat(search.byWords(text, vector(1, 0), ANY_SERVICE, 10)).isEmpty();
    }

    private void store(String id, String service, EmbeddedChunk... chunks) {
        store.replace(
                new KnowledgeDocument(id, DocumentType.RUNBOOK, "Title of " + id, service, "content"),
                Instant.EPOCH,
                List.of(chunks));
    }

    private static EmbeddedChunk chunk(int position, String text, float x, float y) {
        return new EmbeddedChunk(new Chunk(position, List.of("Mitigation", "Fix"), text), vector(x, y));
    }

    private static float[] vector(float x, float y) {
        float[] vector = new float[DIMENSIONS];
        vector[0] = x;
        vector[1] = y;
        return vector;
    }
}
