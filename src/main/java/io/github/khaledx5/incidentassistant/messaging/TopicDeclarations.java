package io.github.khaledx5.incidentassistant.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;
import org.springframework.stereotype.Component;

/** Describes the topics a module needs; the broker does not create them on first use. */
@Component
public class TopicDeclarations {

    private final MessagingProperties.Topics settings;

    TopicDeclarations(MessagingProperties properties) {
        this.settings = properties.topics();
    }

    /** The topic and its dead-letter topic. Both have as many partitions, because a message keeps its own. */
    public NewTopics withDeadLetters(String topic) {
        return new NewTopics(declare(topic), declare(DeadLetters.topicFor(topic)));
    }

    /** Only the topic, for messages this service sends but does not read. */
    public NewTopics withoutDeadLetters(String topic) {
        return new NewTopics(declare(topic));
    }

    private NewTopic declare(String name) {
        return TopicBuilder.name(name)
                .partitions(settings.partitions())
                .replicas(settings.replicas())
                .build();
    }
}
