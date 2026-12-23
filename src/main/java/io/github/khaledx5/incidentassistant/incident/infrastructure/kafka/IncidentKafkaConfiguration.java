package io.github.khaledx5.incidentassistant.incident.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.messaging.TopicDeclarations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;

/** Declares the topics of the incident module. */
@Configuration(proxyBeanMethods = false)
class IncidentKafkaConfiguration {

    @Bean
    NewTopics alertTopics(TopicDeclarations topics) {
        return topics.withDeadLetters(IncidentTopics.ALERTS);
    }

    @Bean
    NewTopics diagnosedTopic(TopicDeclarations topics) {
        return topics.withoutDeadLetters(IncidentTopics.DIAGNOSED);
    }
}
