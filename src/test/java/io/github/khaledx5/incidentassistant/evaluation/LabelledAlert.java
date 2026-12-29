package io.github.khaledx5.incidentassistant.evaluation;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import java.time.Instant;
import java.util.regex.Pattern;

/**
 * An alert with the document a person would open.
 *
 * @param expected id of that document; null when the sample documents do not cover the alert
 * @param cause pattern that the cause in a right diagnosis contains; null when there is no such document
 * @param fix pattern that at least one next step in a right diagnosis contains; null likewise
 */
record LabelledAlert(
        String name, String service, String summary, String description, String expected, String cause, String fix) {

    boolean isCovered() {
        return expected != null;
    }

    LabelledAlert withFix(String newFix) {
        return new LabelledAlert(name, service, summary, description, expected, cause, newFix);
    }

    Alert toAlert() {
        return new Alert(name, name, service, "critical", summary, description, Instant.EPOCH);
    }

    boolean explains(String text) {
        return contains(cause, text);
    }

    boolean fixes(String text) {
        return contains(fix, text);
    }

    private static boolean contains(String pattern, String text) {
        return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(text).find();
    }
}
