package io.github.khaledx5.incidentassistant.knowledge.infrastructure.embedding;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.khaledx5.incidentassistant.knowledge.application.Embedder;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

class EmbeddingWarmUpTest {

    private final Embedder embedder = mock();

    /** A failing runner ends the start of a Spring Boot application. */
    @Test
    void stopsTheStartWhenTheModelDoesNotWork() {
        given(embedder.embed(anyList())).willThrow(new IllegalStateException("download failed"));

        assertThatIllegalStateException()
                .isThrownBy(() -> new EmbeddingWarmUp(embedder).run(new DefaultApplicationArguments()));
    }
}
