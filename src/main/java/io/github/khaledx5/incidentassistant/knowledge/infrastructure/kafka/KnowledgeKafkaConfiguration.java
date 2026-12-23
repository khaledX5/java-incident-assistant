package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.messaging.TopicDeclarations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;

/** Declares the topics of the knowledge module. */
@Configuration(proxyBeanMethods = false)
class KnowledgeKafkaConfiguration {

    @Bean
    NewTopics documentTopics(TopicDeclarations topics) {
        return topics.withDeadLetters(KnowledgeTopics.DOCUMENTS);
    }
}
