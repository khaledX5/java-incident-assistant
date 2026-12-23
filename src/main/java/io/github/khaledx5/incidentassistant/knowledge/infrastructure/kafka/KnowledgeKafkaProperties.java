package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Kafka settings of the knowledge module.
 *
 * @param sendTimeout how long a request waits for the broker to confirm a document
 * @param topicPartitions partitions of the declared topics
 * @param topicReplicas replicas of the declared topics; one is enough for a single local broker
 */
@ConfigurationProperties("knowledge.kafka")
record KnowledgeKafkaProperties(
        @DefaultValue("5s") Duration sendTimeout,
        @DefaultValue("3") int topicPartitions,
        @DefaultValue("1") short topicReplicas) {}
