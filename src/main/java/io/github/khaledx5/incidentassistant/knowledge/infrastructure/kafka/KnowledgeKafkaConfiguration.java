package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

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
        return TopicBuilder.name(KnowledgeTopics.DOCUMENTS)
                .partitions(properties.topicPartitions())
                .replicas(properties.topicReplicas())
                .build();
    }
}
