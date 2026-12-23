package io.github.khaledx5.incidentassistant.incident.domain;

import java.util.List;

/**
 * Decides whether there is enough to go on. A search always returns its best matches, also when nothing
 * in the knowledge base is about the alert, and a model that is given those tends to explain them anyway.
 */
public final class EvidenceGate {

    private final double minSimilarity;

    /** @param minSimilarity what the closest passage has to reach */
    public EvidenceGate(double minSimilarity) {
        if (!(minSimilarity > 0 && minSimilarity < 1)) {
            throw new IllegalArgumentException("minSimilarity must be between 0 and 1");
        }
        this.minSimilarity = minSimilarity;
    }

    public boolean isEnough(List<Evidence> evidence) {
        return evidence.stream().anyMatch(passage -> passage.similarity() >= minSimilarity);
    }
}
