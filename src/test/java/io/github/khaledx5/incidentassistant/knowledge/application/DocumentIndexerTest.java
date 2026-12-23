package io.github.khaledx5.incidentassistant.knowledge.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import io.github.khaledx5.incidentassistant.knowledge.domain.MarkdownChunker;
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
    private final KnowledgeStore store = (document, chunks) -> stored.addAll(chunks);

    @Test
    void embedsEachChunkWithItsTitleAndSection() {
        List<String> embeddedTexts = new ArrayList<>();
        Embedder embedder = texts -> {
            embeddedTexts.addAll(texts);
            return texts.stream().map(text -> new float[] {text.length()}).toList();
        };

        indexer(embedder).index(DOCUMENT);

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
    void storesNothingWhenAnEmbeddingIsMissing() {
        assertThatIllegalStateException()
                .isThrownBy(() -> indexer(texts -> List.of(new float[] {1})).index(DOCUMENT));

        assertThat(stored).isEmpty();
    }

    private DocumentIndexer indexer(Embedder embedder) {
        return new DocumentIndexer(new MarkdownChunker(700), embedder, store);
    }
}
