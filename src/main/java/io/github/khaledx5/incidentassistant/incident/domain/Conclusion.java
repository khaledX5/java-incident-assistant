package io.github.khaledx5.incidentassistant.incident.domain;

/**
 * How the diagnosis of an incident ended.
 *
 * @param diagnosis only present when the status is {@link IncidentStatus#DIAGNOSED}, otherwise null
 */
public record Conclusion(IncidentStatus status, Diagnosis diagnosis) {

    public Conclusion {
        if (status == IncidentStatus.PENDING) {
            throw new IllegalArgumentException("A conclusion cannot be pending");
        }
        if ((status == IncidentStatus.DIAGNOSED) != (diagnosis != null)) {
            throw new IllegalArgumentException("Only a diagnosed incident has a diagnosis");
        }
    }

    public static Conclusion diagnosed(Diagnosis diagnosis) {
        return new Conclusion(IncidentStatus.DIAGNOSED, diagnosis);
    }

    /** Names another document next to the diagnosis. Without a diagnosis nothing changes. */
    public Conclusion withAlsoCheck(Evidence other) {
        return diagnosis == null ? this : diagnosed(diagnosis.withAlsoCheck(other));
    }

    public static Conclusion notEnoughEvidence() {
        return new Conclusion(IncidentStatus.NOT_ENOUGH_EVIDENCE, null);
    }

    public static Conclusion answerRejected() {
        return new Conclusion(IncidentStatus.ANSWER_REJECTED, null);
    }
}
