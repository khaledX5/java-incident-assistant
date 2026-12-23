package io.github.khaledx5.incidentassistant.knowledge.infrastructure.embedding;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.khaledx5.incidentassistant.knowledge.application.Embedder;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.model.transformers.autoconfigure.TransformersEmbeddingModelAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/** The real model with the settings from application.yaml. Downloads the model on its first run. */
@SpringJUnitConfig(classes = SpringAiEmbedder.class, initializers = ConfigDataApplicationContextInitializer.class)
@ImportAutoConfiguration(TransformersEmbeddingModelAutoConfiguration.class)
class EmbeddingModelIT {

    /** Matches the size of the embedding column. */
    private static final int DIMENSIONS = 384;

    @Autowired
    private Embedder embedder;

    @Test
    void placesSimilarProblemsCloseTogether() {
        List<float[]> vectors = embedder.embed(List.of(
                "The database ran out of disk space",
                "Postgres cannot write because the volume is full",
                "How to rotate the TLS certificate of the load balancer"));

        assertThat(vectors).allSatisfy(vector -> assertThat(vector).hasSize(DIMENSIONS));
        assertThat(cosine(vectors.get(0), vectors.get(1))).isGreaterThan(cosine(vectors.get(0), vectors.get(2)) + 0.2);
    }

    /** With the tokenizer's own limit of 128 tokens these two texts would get the same vector. */
    @Test
    void readsPastTheFirst128Tokens() {
        String longStart = "check the queue ".repeat(50);

        List<float[]> vectors = embedder.embed(
                List.of(longStart + "then restart the payment worker", longStart + "then renew the certificate"));

        assertThat(cosine(vectors.get(0), vectors.get(1))).isLessThan(0.9999);
    }

    /** The texts of one call are padded to the same length, which must not change their vectors. */
    @Test
    void givesATextTheSameVectorAloneAndInABatch() {
        String text = "Restart the payment worker";

        float[] alone = embedder.embed(List.of(text)).getFirst();
        float[] inBatch =
                embedder.embed(List.of(text, "a much longer text ".repeat(20))).getFirst();

        assertThat(cosine(alone, inBatch)).isGreaterThan(0.9999);
    }

    private static double cosine(float[] a, float[] b) {
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        return dot / Math.sqrt(normA * normB);
    }
}
