package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.messaging.DeadLetters;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/** Declares the topics of the knowledge module; the broker does not create them on first use. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(KnowledgeKafkaProperties.class)
class KnowledgeKafkaConfiguration {

    @Bean
    NewTopic documentsTopic(KnowledgeKafkaProperties properties) {
        return topic(KnowledgeTopics.DOCUMENTS, properties);
    }

    /** Same number of partitions as the topic it belongs to, because a message keeps its partition. */
    @Bean
    NewTopic documentsDeadLetterTopic(KnowledgeKafkaProperties properties) {
        return topic(DeadLetters.topicFor(KnowledgeTopics.DOCUMENTS), properties);
    }

    private static NewTopic topic(String name, KnowledgeKafkaProperties properties) {
        return TopicBuilder.name(name)
                .partitions(properties.topicPartitions())
                .replicas(properties.topicReplicas())
                .build();
    }
}
