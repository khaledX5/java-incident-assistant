package io.github.khaledx5.incidentassistant.knowledge.application;

import java.util.List;

/** Turns texts into vectors that are close together when the texts mean similar things. */
public interface Embedder {

    /** Returns one vector per text, in the same order. */
    List<float[]> embed(List<String> texts);
}
