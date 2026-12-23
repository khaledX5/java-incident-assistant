package io.github.khaledx5.incidentassistant.messaging;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.stereotype.Component;

/** Sends a message and waits until it is safely on the broker. */
@Component
public class ConfirmedSender {

    private final KafkaOperations<String, Object> kafka;
    private final Duration timeout;

    public ConfirmedSender(KafkaOperations<String, Object> kafka, MessagingProperties properties) {
        this.kafka = kafka;
        this.timeout = properties.sendTimeout();
    }

    /**
     * Messages with the same key stay in the order they were sent.
     *
     * @throws MessageNotSentException when the broker did not confirm it in time
     */
    public void send(String topic, String key, Object message) {
        try {
            kafka.send(topic, key, message).get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MessageNotSentException(topic, key, ex);
        } catch (ExecutionException | TimeoutException | KafkaException ex) {
            throw new MessageNotSentException(topic, key, ex);
        }
    }
}
