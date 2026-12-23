package io.github.khaledx5.incidentassistant.knowledge.domain;

import java.util.List;

/**
 * A piece of a document small enough to be searched and cited on its own.
 *
 * @param position zero-based order of the chunk inside its document
 * @param headings the headings above the text, outermost first; empty for text before any heading
 * @param text the markdown of the chunk, without its headings
 */
public record Chunk(int position, List<String> headings, String text) {

    private static final String HEADING_SEPARATOR = " > ";

    public Chunk {
        headings = List.copyOf(headings);
    }

    /** Where the chunk sits in its document, such as {@code Database is full > Mitigation}. */
    public String section() {
        return String.join(HEADING_SEPARATOR, headings);
    }
}
