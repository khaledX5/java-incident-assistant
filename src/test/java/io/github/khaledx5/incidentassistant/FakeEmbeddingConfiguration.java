package io.github.khaledx5.incidentassistant;

import java.util.List;
import java.util.stream.IntStream;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Stands in for the real embedding model where a test is not about meaning: the same text always
 * gets the same vector, and nothing is downloaded. Use it with {@code spring.ai.model.embedding=none}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeEmbeddingConfiguration {

    public static final int DIMENSIONS = 384;

    @Bean
    EmbeddingModel fakeEmbeddingModel() {
        return new FakeEmbeddingModel();
    }

    private static final class FakeEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<String> texts = request.getInstructions();
            return new EmbeddingResponse(IntStream.range(0, texts.size())
                    .mapToObj(index -> new Embedding(vectorOf(texts.get(index)), index))
                    .toList());
        }

        @Override
        public float[] embed(Document document) {
            return vectorOf(document.getText());
        }

        private static float[] vectorOf(String text) {
            float[] vector = new float[DIMENSIONS];
            vector[Math.floorMod(text.hashCode(), DIMENSIONS)] = 1;
            return vector;
        }
    }
}
