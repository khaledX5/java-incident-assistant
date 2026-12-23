package io.github.khaledx5.incidentassistant.knowledge.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for turning documents into searchable chunks.
 *
 * @param maxChunkSize most characters in one chunk. The embedding model ignores everything after its
 *     256th token, so a bigger chunk would have a tail that can never be found by meaning.
 */
@ConfigurationProperties("knowledge")
record KnowledgeProperties(@DefaultValue("700") int maxChunkSize) {}
