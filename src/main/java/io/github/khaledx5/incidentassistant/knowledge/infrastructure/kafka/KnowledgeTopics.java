package io.github.khaledx5.incidentassistant.knowledge.infrastructure.kafka;

/** Names of the Kafka topics the knowledge module uses. */
final class KnowledgeTopics {

    /** Documents waiting to be indexed, keyed by document id. */
    static final String DOCUMENTS = "knowledge.documents";

    private KnowledgeTopics() {}
}
