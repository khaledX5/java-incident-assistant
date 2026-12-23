package io.github.khaledx5.incidentassistant.knowledge.application;

import io.github.khaledx5.incidentassistant.knowledge.domain.Chunk;

/** A chunk together with the vector it is searched by. */
public record EmbeddedChunk(Chunk chunk, float[] embedding) {}
