package io.github.khaledx5.incidentassistant.incident.domain;

import java.util.List;

/**
 * Decides whether there is enough to go on. A search always returns its best matches, also when nothing
 * in the knowledge base is about the alert, and a model that is given those tends to explain them anyway.
 */
public final class EvidenceGate {

    private final double minSimilarity;
    private final double maxLead;

    /**
     * @param minSimilarity what the closest passage has to reach
     * @param maxLead how much more similar the evidence may be than another document that is still worth a look
     */
    public EvidenceGate(double minSimilarity, double maxLead) {
        if (!(minSimilarity > 0 && minSimilarity < 1)) {
            throw new IllegalArgumentException("minSimilarity must be between 0 and 1");
        }
        if (!(maxLead >= 0 && maxLead < 1)) {
            throw new IllegalArgumentException("maxLead must be at least 0 and below 1");
        }
        this.minSimilarity = minSimilarity;
        this.maxLead = maxLead;
    }

    public boolean isEnough(List<Evidence> evidence) {
        return evidence.stream().anyMatch(passage -> passage.similarity() >= minSimilarity);
    }

    /**
     * Whether a passage of another document is not far behind the evidence. It can even be ahead, because the
     * evidence is also chosen by the words it shares with the alert.
     */
    public boolean isCloseSecond(Evidence other, List<Evidence> evidence) {
        return other.similarity() >= minSimilarity
                && evidence.stream().allMatch(passage -> passage.similarity() - other.similarity() <= maxLead);
    }
}
