package io.github.khaledx5.incidentassistant.knowledge.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.fail;

import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import io.github.khaledx5.incidentassistant.knowledge.domain.MarkdownChunker;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DocumentIndexerTest {

    private static final KnowledgeDocument DOCUMENT = new KnowledgeDocument(
            "database-full",
            DocumentType.RUNBOOK,
            "Database is full",
            "checkout",
            "## Symptoms\nWrites fail.\n## Mitigation\nDelete old partitions.");

    private final List<EmbeddedChunk> stored = new ArrayList<>();
    private String storedHash;
    private boolean newerIsStored;
    private final KnowledgeStore store = new KnowledgeStore() {
        @Override
        public boolean confirmUnchanged(KnowledgeDocument document, Instant submittedAt) {
            return document.contentHash().equals(storedHash);
        }

        @Override
        public boolean replace(KnowledgeDocument document, Instant submittedAt, List<EmbeddedChunk> chunks) {
            return !newerIsStored && stored.addAll(chunks);
        }
    };

    @Test
    void embedsEachChunkWithItsTitleAndSection() {
        List<String> embeddedTexts = new ArrayList<>();
        Embedder embedder = texts -> {
            embeddedTexts.addAll(texts);
            return texts.stream().map(text -> new float[] {text.length()}).toList();
        };

        indexer(embedder).index(DOCUMENT, Instant.EPOCH);

        assertThat(embeddedTexts)
                .containsExactly(
                        "Database is full\nSymptoms\nWrites fail.",
                        "Database is full\nMitigation\nDelete old partitions.");
        assertThat(stored)
                .extracting(chunk -> chunk.chunk().text())
                .containsExactly("Writes fail.", "Delete old partitions.");
        assertThat(stored)
                .extracting(chunk -> (int) chunk.embedding()[0])
                .containsExactly(
                        embeddedTexts.get(0).length(), embeddedTexts.get(1).length());
    }

    @Test
    void skipsAVersionThatIsAlreadyStored() {
        storedHash = DOCUMENT.contentHash();

        indexer(texts -> fail("nothing should be embedded")).index(DOCUMENT, Instant.EPOCH);

        assertThat(stored).isEmpty();
    }

    @Test
    void indexesAChangedVersion() {
        storedHash = "the hash of an older version";

        indexer(texts -> texts.stream().map(text -> new float[] {1}).toList()).index(DOCUMENT, Instant.EPOCH);

        assertThat(stored).hasSize(2);
    }

    /** It must not look like a failure, or the message would be tried again and end in the dead-letter topic. */
    @Test
    void acceptsThatANewerVersionIsStored() {
        newerIsStored = true;

        indexer(texts -> texts.stream().map(text -> new float[] {1}).toList()).index(DOCUMENT, Instant.EPOCH);

        assertThat(stored).isEmpty();
    }

    @Test
    void storesNothingWhenAnEmbeddingIsMissing() {
        assertThatIllegalStateException()
                .isThrownBy(() -> indexer(texts -> List.of(new float[] {1})).index(DOCUMENT, Instant.EPOCH));

        assertThat(stored).isEmpty();
    }

    private DocumentIndexer indexer(Embedder embedder) {
        return new DocumentIndexer(new MarkdownChunker(700), embedder, store);
    }
}
