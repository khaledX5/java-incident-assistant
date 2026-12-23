package io.github.khaledx5.incidentassistant.incident.domain;

import java.util.List;

/**
 * Something a model says, before anyone checked it.
 *
 * @param sources the numbers of the passages it is based on; the first passage is number 1
 */
public record Claim(String text, List<Integer> sources) {

    public Claim {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("A claim needs a text");
        }
        sources = sources == null ? List.of() : List.copyOf(sources);
    }
}
