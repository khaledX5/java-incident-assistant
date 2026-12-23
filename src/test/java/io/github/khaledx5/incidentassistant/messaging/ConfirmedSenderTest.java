package io.github.khaledx5.incidentassistant.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaOperations;

class ConfirmedSenderTest {

    private final KafkaOperations<String, Object> kafka = mock();
    private final ConfirmedSender sender =
            new ConfirmedSender(kafka, new MessagingProperties(Duration.ofMillis(50), null, null));

    @Test
    void returnsOnceTheBrokerHasTheMessage() {
        given(kafka.send("topic", "key", "message")).willReturn(CompletableFuture.completedFuture(null));

        assertThatNoException().isThrownBy(() -> sender.send("topic", "key", "message"));
    }

    @Test
    void failsWhenTheBrokerRejectsTheMessage() {
        given(kafka.send("topic", "key", "message"))
                .willReturn(CompletableFuture.failedFuture(new KafkaException("rejected")));

        assertNotSent();
    }

    @Test
    void failsWhenTheBrokerDoesNotAnswerInTime() {
        given(kafka.send("topic", "key", "message")).willReturn(new CompletableFuture<>());

        assertNotSent();
    }

    @Test
    void failsWhenTheBrokerIsUnreachable() {
        given(kafka.send("topic", "key", "message")).willThrow(new KafkaException("no metadata"));

        assertNotSent();
    }

    @Test
    void keepsTheInterruptFlag() {
        given(kafka.send("topic", "key", "message")).willReturn(new CompletableFuture<>());
        Thread.currentThread().interrupt();

        assertNotSent();
        assertThat(Thread.interrupted()).isTrue();
    }

    private void assertNotSent() {
        assertThatExceptionOfType(MessageNotSentException.class)
                .isThrownBy(() -> sender.send("topic", "key", "message"))
                .withMessageContaining("key on topic");
    }
}
