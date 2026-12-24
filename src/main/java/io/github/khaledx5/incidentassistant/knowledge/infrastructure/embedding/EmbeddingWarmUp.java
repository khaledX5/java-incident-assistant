package io.github.khaledx5.incidentassistant.knowledge.infrastructure.embedding;

import io.github.khaledx5.incidentassistant.knowledge.application.Embedder;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Uses the embedding model once before the service reports that it is ready.
 *
 * <p>The in-process model fetches a native library of about 200 MB on its first use. Without this, the first
 * alert would wait for that download. When it fails the service does not start, because it can neither index
 * nor search without the model.
 */
@Component
class EmbeddingWarmUp implements ApplicationRunner {

    private final Embedder embedder;

    EmbeddingWarmUp(Embedder embedder) {
        this.embedder = embedder;
    }

    @Override
    public void run(ApplicationArguments args) {
        embedder.embed(List.of("warm-up"));
    }
}
