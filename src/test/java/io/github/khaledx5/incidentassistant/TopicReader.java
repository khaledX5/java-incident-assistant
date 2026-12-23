package io.github.khaledx5.incidentassistant;

import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.testcontainers.kafka.KafkaContainer;

/** Looks into a topic without being part of the application's consumer group. */
public final class TopicReader {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    private final Map<String, Object> settings;

    public TopicReader(KafkaContainer broker) {
        this.settings = Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBootstrapServers());
    }

    /** Reads the topic from its start until a message with this key shows up. */
    public String awaitMessage(String topic, String key) {
        try (KafkaConsumer<String, byte[]> consumer =
                new KafkaConsumer<>(settings, new StringDeserializer(), new ByteArrayDeserializer())) {
            List<TopicPartition> partitions = consumer.partitionsFor(topic).stream()
                    .map(partition -> new TopicPartition(topic, partition.partition()))
                    .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            return await().atMost(TIMEOUT)
                    .pollInSameThread()
                    .until(() -> nextValueOf(key, consumer), value -> value != null);
        }
    }

    private static String nextValueOf(String key, KafkaConsumer<String, byte[]> consumer) {
        for (ConsumerRecord<String, byte[]> message : consumer.poll(Duration.ofMillis(200))) {
            if (key.equals(message.key())) {
                return new String(message.value(), StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
