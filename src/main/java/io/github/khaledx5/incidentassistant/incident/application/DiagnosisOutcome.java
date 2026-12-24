package io.github.khaledx5.incidentassistant.incident.application;

import java.util.Locale;

/**
 * How a try to diagnose an alert ended, for the metrics. Finer than the status of the incident: it also
 * tells who refused, and counts the tries without any result.
 */
enum DiagnosisOutcome {
    DIAGNOSED,
    /** No passage was close enough to the alert, so the model was not asked. */
    REFUSED_BY_GATE,
    /** The model found that the passages are not about the alert. */
    REFUSED_BY_MODEL,
    /** The answer of the model could not be shown to an engineer. */
    ANSWER_REJECTED,
    /** There was no answer, for example because the model could not be reached. */
    FAILED;

    String tag() {
        return name().toLowerCase(Locale.ROOT);
    }
}
