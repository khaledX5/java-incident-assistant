package io.github.khaledx5.incidentassistant.knowledge.infrastructure.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.knowledge.application.EmbeddedChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.Chunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.util.Arrays;
import java.util.List;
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

/** The test itself runs without a transaction, so that the store's own transaction is the one tested. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, PostgresKnowledgeStore.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PostgresKnowledgeStoreIT {

    private static final int DIMENSIONS = 384;

    @Autowired
    private PostgresKnowledgeStore store;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void emptyTheTables() {
        jdbc.sql("DELETE FROM knowledge_document").update();
    }

    @Test
    void storesADocumentWithItsChunks() {
        store.replace(document("First"), List.of(chunk(0, "one", 0), chunk(1, "two", 1)));

        assertThat(titles()).containsExactly("First");
        assertThat(chunkTexts()).containsExactly("Fix: one", "Fix: two");
    }

    @Test
    void remembersTheHashOfTheStoredVersion() {
        assertThat(store.contentHashOf("database-full")).isEmpty();

        store.replace(document("First"), List.of());

        assertThat(store.contentHashOf("database-full"))
                .contains(document("First").contentHash());
    }

    @Test
    void findsTheClosestChunkByVector() {
        store.replace(document("First"), List.of(chunk(0, "one", 0), chunk(1, "two", 1)));

        String closest = jdbc.sql("SELECT content FROM knowledge_chunk ORDER BY embedding <=> ?::vector LIMIT 1")
                .param(Arrays.toString(unitVector(1)))
                .query(String.class)
                .single();

        assertThat(closest).isEqualTo("two");
    }

    @Test
    void replacesTheEarlierVersion() {
        store.replace(document("First"), List.of(chunk(0, "one", 0), chunk(1, "two", 1)));
        store.replace(document("Second"), List.of(chunk(0, "three", 2)));

        assertThat(titles()).containsExactly("Second");
        assertThat(chunkTexts()).containsExactly("Fix: three");
    }

    @Test
    void keepsTheEarlierVersionWhenTheNewOneCannotBeStored() {
        store.replace(document("First"), List.of(chunk(0, "one", 0)));

        EmbeddedChunk wrongSize = new EmbeddedChunk(new Chunk(0, List.of(), "broken"), new float[] {1});
        assertThatExceptionOfType(DataAccessException.class)
                .isThrownBy(() -> store.replace(document("Second"), List.of(wrongSize)));

        assertThat(titles()).containsExactly("First");
        assertThat(chunkTexts()).containsExactly("Fix: one");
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
