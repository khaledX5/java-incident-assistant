package io.github.khaledx5.incidentassistant.incident.domain;

import java.util.List;
import java.util.Objects;

/**
 * Something a model says, before anyone checked it.
 *
 * @param sources the numbers of the passages it is based on; the first passage is number 1
 */
public record Claim(String text, List<Integer> sources) {

    public Claim {
        // PostgreSQL cannot store the NUL character.
        text = text == null ? "" : text.replace("\0", "");
        if (text.isBlank()) {
            throw new IllegalArgumentException("A claim needs a text");
        }
        sources = sources == null ? List.of() : sources;
        if (sources.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("A source needs a number");
        }
        sources = List.copyOf(sources);
    }
}
