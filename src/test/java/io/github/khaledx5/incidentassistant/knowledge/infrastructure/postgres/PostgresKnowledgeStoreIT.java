package io.github.khaledx5.incidentassistant.knowledge.infrastructure.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.knowledge.application.EmbeddedChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.Chunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** The test itself runs without a transaction, so that the store's own transaction is the one tested. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, PostgresKnowledgeStore.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PostgresKnowledgeStoreIT {

    private static final int DIMENSIONS = 384;
    private static final Instant MORNING = Instant.parse("2026-01-01T08:00:00Z");
    private static final Instant NOON = Instant.parse("2026-01-01T12:00:00Z");
    private static final Instant EVENING = Instant.parse("2026-01-01T20:00:00Z");

    @Autowired
    private PostgresKnowledgeStore store;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TransactionTemplate transactions;

    @BeforeEach
    void emptyTheTables() {
        jdbc.sql("DELETE FROM knowledge_document").update();
    }

    @Test
    void storesADocumentWithItsChunks() {
        store.replace(document("First"), MORNING, List.of(chunk(0, "one", 0), chunk(1, "two", 1)));

        assertThat(titles()).containsExactly("First");
        assertThat(chunkTexts()).containsExactly("Fix: one", "Fix: two");
    }

    @Test
    void recognizesOnlyTheStoredVersion() {
        assertThat(store.confirmUnchanged(document("First"), MORNING)).isFalse();

        store.replace(document("First"), MORNING, List.of());

        assertThat(store.confirmUnchanged(document("First"), MORNING)).isTrue();
        assertThat(store.confirmUnchanged(document("Second"), MORNING)).isFalse();
    }

    @Test
    void keepsTheStoredVersionWhenAnOlderOneArrivesLate() {
        store.replace(document("Second"), NOON, List.of(chunk(0, "new", 0)));

        assertThat(store.replace(document("First"), MORNING, List.of(chunk(0, "old", 1))))
                .isFalse();

        assertThat(titles()).containsExactly("Second");
        assertThat(chunkTexts()).containsExactly("Fix: new");
    }

    /** First, Second, First again: the author went back, so a late Second is out of date. */
    @Test
    void countsAVersionThatWasSubmittedAgainAsNew() {
        store.replace(document("First"), MORNING, List.of(chunk(0, "one", 0)));
        store.confirmUnchanged(document("First"), EVENING);

        assertThat(store.replace(document("Second"), NOON, List.of())).isFalse();
        assertThat(titles()).containsExactly("First");
    }

    @Test
    void doesNotMoveTheTimeBackWhenARepeatedVersionArrivesLate() {
        store.replace(document("First"), EVENING, List.of(chunk(0, "one", 0)));
        store.confirmUnchanged(document("First"), MORNING);

        assertThat(store.replace(document("Second"), NOON, List.of())).isFalse();
    }

    /** The older version is written while the newer one is still in its transaction. */
    @Test
    void letsTheNewerVersionWinWhenBothAreWrittenAtOnce() throws Exception {
        store.replace(document("Zero"), Instant.EPOCH, List.of());
        CountDownLatch written = new CountDownLatch(1);
        try (ExecutorService other = Executors.newSingleThreadExecutor()) {
            Future<Boolean> older = transactions.execute(status -> {
                store.replace(document("Second"), NOON, List.of(chunk(0, "new", 0)));
                Future<Boolean> late = other.submit(() -> {
                    written.countDown();
                    return store.replace(document("First"), MORNING, List.of(chunk(0, "old", 1)));
                });
                awaitBlocked(written);
                return late;
            });

            assertThat(older.get(10, TimeUnit.SECONDS)).isFalse();
        }
        assertThat(chunkTexts()).containsExactly("Fix: new");
    }

    /** Returns once the other write waits for the row this transaction has locked. */
    private void awaitBlocked(CountDownLatch started) {
        try {
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
        await().until(() -> jdbc.sql("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'")
                        .query(Integer.class)
                        .single()
                > 0);
    }

    @Test
    void findsTheClosestChunkByVector() {
        store.replace(document("First"), MORNING, List.of(chunk(0, "one", 0), chunk(1, "two", 1)));

        String closest = jdbc.sql("SELECT content FROM knowledge_chunk ORDER BY embedding <=> ?::vector LIMIT 1")
                .param(Arrays.toString(unitVector(1)))
                .query(String.class)
                .single();

        assertThat(closest).isEqualTo("two");
    }

    @Test
    void replacesTheEarlierVersion() {
        store.replace(document("First"), MORNING, List.of(chunk(0, "one", 0), chunk(1, "two", 1)));
        store.replace(document("Second"), NOON, List.of(chunk(0, "three", 2)));

        assertThat(titles()).containsExactly("Second");
        assertThat(chunkTexts()).containsExactly("Fix: three");
    }

    @Test
    void changesWhichDocumentIsAmended() {
        store.replace(document("First"), MORNING, List.of());
        assertThat(amended()).isNull();

        KnowledgeDocument amendment = new KnowledgeDocument(
                "database-full",
                DocumentType.RUNBOOK,
                "Second",
                "checkout",
                "content",
                Optional.of("base"),
                Optional.of(MORNING));
        store.replace(amendment, NOON, List.of());
        assertThat(amended()).isEqualTo("base");
        assertThat(effectiveFrom()).isEqualTo(MORNING);

        store.replace(document("Third"), EVENING, List.of());
        assertThat(amended()).isNull();
        assertThat(effectiveFrom()).isNull();
    }

    @Test
    void keepsTheEarlierVersionWhenTheNewOneCannotBeStored() {
        store.replace(document("First"), MORNING, List.of(chunk(0, "one", 0)));

        EmbeddedChunk wrongSize = new EmbeddedChunk(new Chunk(0, List.of(), "broken"), new float[] {1});
        assertThatExceptionOfType(DataAccessException.class)
                .isThrownBy(() -> store.replace(document("Second"), NOON, List.of(wrongSize)));

        assertThat(titles()).containsExactly("First");
        assertThat(chunkTexts()).containsExactly("Fix: one");
    }

    private String amended() {
        return jdbc.sql("SELECT amends FROM knowledge_document")
                .query((row, number) -> row.getString("amends"))
                .list()
                .getFirst();
    }

    private Instant effectiveFrom() {
        return jdbc
                .sql("SELECT effective_from FROM knowledge_document")
                .query((row, number) -> row.getTimestamp("effective_from"))
                .list()
                .stream()
                .map(time -> time == null ? null : time.toInstant())
                .toList()
                .getFirst();
    }

    private List<String> titles() {
        return jdbc.sql("SELECT title FROM knowledge_document")
                .query(String.class)
                .list();
    }

    private List<String> chunkTexts() {
        return jdbc.sql("SELECT section || ': ' || content FROM knowledge_chunk ORDER BY position")
                .query(String.class)
                .list();
    }

    private static KnowledgeDocument document(String title) {
        return new KnowledgeDocument("database-full", DocumentType.RUNBOOK, title, "checkout", "content");
    }

    private static EmbeddedChunk chunk(int position, String text, int direction) {
        return new EmbeddedChunk(new Chunk(position, List.of("Fix"), text), unitVector(direction));
    }

    private static float[] unitVector(int direction) {
        float[] vector = new float[DIMENSIONS];
        vector[direction] = 1;
        return vector;
    }
}
