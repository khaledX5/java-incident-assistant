package io.github.khaledx5.incidentassistant.messaging;

import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Retries a failed message in place, then moves it to the dead-letter topic of its topic.
 *
 * <p>Retry topics would let the messages behind a failed one overtake it. Here order matters: an old
 * version of a document that is retried after the next version was indexed would bring the old text
 * back. The price is that a failing message holds up its partition for the length of the retries.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MessagingProperties.class)
class KafkaErrorHandlingConfiguration {

    private static final Logger log = LoggerFactory.getLogger(KafkaErrorHandlingConfiguration.class);

    @Bean
    DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<?, ?> template, ProducerFactory<?, ?> producers, MessagingProperties properties) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                deadLetterTemplates(template, producers), KafkaErrorHandlingConfiguration::deadLetterDestination);
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff(properties.retry()));
        // The message itself is wrong, so trying again cannot help. Unreadable messages are already
        // treated this way by default.
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }

    /** An unreadable message is kept as the bytes that arrived; everything else is written as JSON. */
    private static Map<Class<?>, KafkaOperations<?, ?>> deadLetterTemplates(
            KafkaTemplate<?, ?> json, ProducerFactory<?, ?> producers) {
        Map<Class<?>, KafkaOperations<?, ?>> templates = new LinkedHashMap<>();
        templates.put(
                byte[].class,
                new KafkaTemplate<>(
                        producers, Map.of(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class)));
        templates.put(Object.class, json);
        return templates;
    }

    private static TopicPartition deadLetterDestination(ConsumerRecord<?, ?> message, Exception cause) {
        String deadLetterTopic = DeadLetters.topicFor(message.topic());
        log.error(
                "Moving the message with key {} from {} (partition {}, offset {}) to {}",
                message.key(),
                message.topic(),
                message.partition(),
                message.offset(),
                deadLetterTopic,
                cause);
        return new TopicPartition(deadLetterTopic, message.partition());
    }

    private static ExponentialBackOff backOff(MessagingProperties.Retry retry) {
        ExponentialBackOff backOff = new ExponentialBackOff(retry.delay().toMillis(), retry.multiplier());
        backOff.setMaxInterval(retry.maxDelay().toMillis());
        backOff.setMaxAttempts(retry.attempts() - 1L);
        return backOff;
    }
}
