package io.github.khaledx5.incidentassistant.knowledge.domain;

import java.time.Instant;
import java.util.Optional;

/**
 * A question to the knowledge base.
 *
 * @param text what to look for, in plain words or copied from an alert
 * @param service only look at documents about this service; empty means all of them
 * @param limit most chunks to return
 * @param at leave out amendments that were not valid yet at this time
 */
public record SearchQuery(String text, Optional<String> service, int limit, Instant at) {

    public SearchQuery {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("text must not be blank");
        }
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be at least 1");
        }
    }

    /**
     * The error codes and names in the text, separated by spaces; empty when it is only ordinary
     * language.
     */
    public Optional<String> exactTokens() {
        return Optional.of(ExactTokens.in(text)).filter(tokens -> !tokens.isEmpty());
    }
}
