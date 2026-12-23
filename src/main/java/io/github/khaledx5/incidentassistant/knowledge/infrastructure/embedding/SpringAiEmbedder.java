package io.github.khaledx5.incidentassistant.knowledge.infrastructure.embedding;

import io.github.khaledx5.incidentassistant.knowledge.application.Embedder;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

/** {@link Embedder} on top of whichever embedding model Spring AI is configured with. */
@Component
class SpringAiEmbedder implements Embedder {

    /** The in-process model computes a whole call at once, so a long document is sent in parts. */
    static final int BATCH_SIZE = 32;

    private final EmbeddingModel model;

    SpringAiEmbedder(EmbeddingModel model) {
        this.model = model;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<float[]> embeddings = new ArrayList<>(texts.size());
        for (int start = 0; start < texts.size(); start += BATCH_SIZE) {
            embeddings.addAll(model.embed(texts.subList(start, Math.min(start + BATCH_SIZE, texts.size()))));
        }
        return embeddings;
    }
}
