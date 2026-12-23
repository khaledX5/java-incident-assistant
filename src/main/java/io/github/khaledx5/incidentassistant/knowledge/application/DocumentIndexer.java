package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.Chunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import io.github.khaledx5.incidentassistant.knowledge.domain.MarkdownChunker;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Makes a document searchable: splits it, embeds every chunk and stores the result.
 *
 * <p>A version that is already stored is skipped, so handling the same message twice is safe and
 * sending every runbook again after a small edit only costs the edited one.
 */
@Service
public class DocumentIndexer {

    private static final Logger log = LoggerFactory.getLogger(DocumentIndexer.class);

    private final MarkdownChunker chunker;
    private final Embedder embedder;
    private final KnowledgeStore store;

    DocumentIndexer(MarkdownChunker chunker, Embedder embedder, KnowledgeStore store) {
        this.chunker = chunker;
        this.embedder = embedder;
        this.store = store;
    }

    public void index(KnowledgeDocument document) {
        if (store.contentHashOf(document.id())
                .filter(document.contentHash()::equals)
                .isPresent()) {
            log.info("Document {} has not changed, nothing to index", document.id());
            return;
        }
        List<Chunk> chunks = chunker.chunk(document.content());
        // Embedding is the slow part, so it is finished before the store opens a transaction.
        List<float[]> embeddings = embedder.embed(
                chunks.stream().map(chunk -> textToEmbed(document, chunk)).toList());
        store.replace(document, pair(chunks, embeddings));
        log.info("Indexed document {} as {} chunks", document.id(), chunks.size());
    }

    /** The title and headings often name the problem while the text below only says "restart it". */
    private static String textToEmbed(KnowledgeDocument document, Chunk chunk) {
        return String.join("\n", document.title(), chunk.section(), chunk.text());
    }

    private static List<EmbeddedChunk> pair(List<Chunk> chunks, List<float[]> embeddings) {
        if (chunks.size() != embeddings.size()) {
            throw new IllegalStateException("Expected " + chunks.size() + " embeddings but got " + embeddings.size());
        }
        List<EmbeddedChunk> embedded = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            embedded.add(new EmbeddedChunk(chunks.get(i), embeddings.get(i)));
        }
        return embedded;
    }
}
