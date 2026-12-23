package io.github.khaledx5.incidentassistant.knowledge.infrastructure.embedding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;

class SpringAiEmbedderTest {

    private final EmbeddingModel model = mock();
    private final SpringAiEmbedder embedder = new SpringAiEmbedder(model);

    @Test
    void sendsManyTextsInBatchesAndKeepsTheirOrder() {
        given(model.embed(anyList()))
                .willAnswer(call -> call.<List<String>>getArgument(0).stream()
                        .map(text -> new float[] {Float.parseFloat(text)})
                        .toList());
        int count = 2 * SpringAiEmbedder.BATCH_SIZE + 1;

        List<float[]> embeddings = embedder.embed(
                IntStream.range(0, count).mapToObj(String::valueOf).toList());

        assertThat(embeddings)
                .extracting(vector -> (int) vector[0])
                .containsExactlyElementsOf(IntStream.range(0, count).boxed().toList());
        verify(model, times(3)).embed(anyList());
    }

    @Test
    void doesNotCallTheModelWithoutTexts() {
        assertThat(embedder.embed(List.of())).isEmpty();
        verify(model, times(0)).embed(anyList());
    }
}
