package io.github.khaledx5.incidentassistant.evaluation;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import java.time.Instant;

/**
 * An alert with the document a person would open.
 *
 * @param expected id of that document; null when the sample documents do not cover the alert
 */
record LabelledAlert(String name, String service, String summary, String description, String expected) {

    boolean isCovered() {
        return expected != null;
    }

    Alert toAlert() {
        return new Alert(name, name, service, "critical", summary, description, Instant.EPOCH);
    }
}
