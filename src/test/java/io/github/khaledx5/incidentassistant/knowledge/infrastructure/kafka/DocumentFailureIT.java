package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.khaledx5.incidentassistant.FakeEmbeddingModel;
import io.github.khaledx5.incidentassistant.IntegrationTest;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.testcontainers.kafka.KafkaContainer;

@IntegrationTest
class DocumentFailureIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final int PARTITION = 0;

    @Autowired
    private KafkaTemplate<String, Object> kafka;

    @Autowired
    private ProducerFactory<String, Object> producers;

    @Autowired
    private KafkaContainer broker;

    @Autowired
    private FakeEmbeddingModel embeddingModel;

    @Autowired
    private JdbcClient jdbc;

    @Value("${messaging.retry.attempts}")
    private int attempts;

    @Test
    void indexesADocumentOnceAShortFailureIsOver() {
        embeddingModel.failFor("flaky text", attempts - 1);

        send("failure-short", "flaky text");

        awaitIndexed("failure-short");
        assertThat(embeddingModel.callsFor("flaky text")).isEqualTo(attempts);
    }

    @Test
    void setsADocumentAsideWhenItKeepsFailing() {
        embeddingModel.failFor("hopeless text", Integer.MAX_VALUE);

        send("failure-lasting", "hopeless text");
        send("failure-next", "the document behind it");

        awaitIndexed("failure-next");
        assertThat(embeddingModel.callsFor("hopeless text")).isEqualTo(attempts);
        assertThat(deadLetter("failure-lasting")).contains("\"content\":\"hopeless text\"");
        assertThat(isIndexed("failure-lasting")).isFalse();
    }

    @Test
    void doesNotRetryAnInvalidDocument() {
        send("Not A Slug", "text");

        assertThat(deadLetter("Not A Slug")).contains("\"id\":\"Not A Slug\"");
    }

    @Test
    void keepsAnUnreadableMessageAsItArrived() {
        KafkaTemplate<String, Object> raw = new KafkaTemplate<>(
                producers, Map.of(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class));

        raw.send(
                        KnowledgeTopics.DOCUMENTS,
                        PARTITION,
                        "failure-unreadable",
                        "{not json".getBytes(StandardCharsets.UTF_8))
                .join();
        send("failure-after-unreadable", "text");

        awaitIndexed("failure-after-unreadable");
        assertThat(deadLetter("failure-unreadable")).isEqualTo("{not json");
    }

    private void send(String id, String content) {
        DocumentSubmitted message = new DocumentSubmitted(id, DocumentType.RUNBOOK, "Title", "checkout", content);
        kafka.send(KnowledgeTopics.DOCUMENTS, PARTITION, id, message).join();
    }

    private void awaitIndexed(String documentId) {
        await().atMost(TIMEOUT).until(() -> isIndexed(documentId));
    }

    private boolean isIndexed(String documentId) {
        return jdbc.sql("SELECT count(*) FROM knowledge_chunk WHERE document_id = ?")
                        .param(documentId)
                        .query(Integer.class)
                        .single()
                > 0;
    }

    /** Reads the dead-letter topic from its start until the message with this key shows up. */
    private String deadLetter(String key) {
        TopicPartition partition = new TopicPartition("knowledge.documents-dlt", PARTITION);
        Map<String, Object> settings = Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBootstrapServers());
        try (KafkaConsumer<String, byte[]> consumer =
                new KafkaConsumer<>(settings, new StringDeserializer(), new ByteArrayDeserializer())) {
            consumer.assign(List.of(partition));
            consumer.seekToBeginning(List.of(partition));
            return await().atMost(TIMEOUT)
                    .pollInSameThread()
                    .until(() -> valueOf(key, consumer), value -> value != null);
        }
    }

    private static String valueOf(String key, KafkaConsumer<String, byte[]> consumer) {
        for (ConsumerRecord<String, byte[]> message : consumer.poll(Duration.ofMillis(200))) {
            if (key.equals(message.key())) {
                return new String(message.value(), StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
