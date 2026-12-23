package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.SearchQuery;
import java.util.List;
import org.springframework.stereotype.Service;

/** Answers a question with the chunks of runbooks and postmortems that fit it best. */
@Service
public class KnowledgeSearch {

    private final Embedder embedder;
    private final ChunkSearch chunks;

    KnowledgeSearch(Embedder embedder, ChunkSearch chunks) {
        this.embedder = embedder;
        this.chunks = chunks;
    }

    public List<FoundChunk> search(SearchQuery query) {
        float[] embedding = embedder.embed(List.of(query.text())).getFirst();
        return chunks.byMeaning(embedding, query.service(), query.limit());
    }
}
