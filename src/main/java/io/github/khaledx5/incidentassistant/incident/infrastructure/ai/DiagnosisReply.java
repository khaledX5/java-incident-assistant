package io.github.khaledx5.incidentassistant.incident.infrastructure.ai;

import io.github.khaledx5.incidentassistant.incident.domain.Claim;
import io.github.khaledx5.incidentassistant.incident.domain.ModelAnswer;
import java.util.List;

/** The JSON a model is asked for. Its schema is derived from this record. */
record DiagnosisReply(Boolean enoughEvidence, ReplyClaim cause, List<ReplyClaim> nextSteps) {

    /** @throws IllegalArgumentException when a part of the explanation is missing */
    ModelAnswer toAnswer() {
        if (enoughEvidence == null) {
            throw new IllegalArgumentException("The reply does not say whether the evidence is enough");
        }
        if (!enoughEvidence) {
            return new ModelAnswer.NotEnoughEvidence();
        }
        if (cause == null || nextSteps == null || nextSteps.contains(null)) {
            throw new IllegalArgumentException("The explanation is incomplete");
        }
        return new ModelAnswer.Explanation(
                cause.toClaim(), nextSteps.stream().map(ReplyClaim::toClaim).toList());
    }

    record ReplyClaim(String text, List<Integer> sources) {

        private Claim toClaim() {
            return new Claim(text, sources);
        }
    }
}
