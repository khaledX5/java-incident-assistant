package io.github.khaledx5.incidentassistant.incident.domain;

import java.util.List;

/** What a model makes of an alert and the evidence. */
public sealed interface ModelAnswer {

    /** The model found that the evidence is not about this alert. */
    record NotEnoughEvidence() implements ModelAnswer {}

    /** @param nextSteps what to do, the first step first */
    record Explanation(Claim cause, List<Claim> nextSteps) implements ModelAnswer {

        public Explanation {
            if (cause == null) {
                throw new IllegalArgumentException("An explanation needs a cause");
            }
            if (nextSteps == null || nextSteps.isEmpty()) {
                throw new IllegalArgumentException("An explanation needs a next step");
            }
            nextSteps = List.copyOf(nextSteps);
        }
    }
}
