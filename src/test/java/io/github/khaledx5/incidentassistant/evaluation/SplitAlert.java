package io.github.khaledx5.incidentassistant.evaluation;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

/**
 * An alert with two problems at once, each explained by another document.
 *
 * @param expected ids of both documents
 * @param fixes one pattern per document, in the same order; a complete answer has a next step for each
 */
record SplitAlert(
        String name, String service, String summary, String description, List<String> expected, List<String> fixes) {

    Alert toAlert() {
        return new Alert(name, name, service, "critical", summary, description, Instant.EPOCH);
    }

    /** How many of the two problems the steps solve. */
    long fixedBy(List<String> steps) {
        return fixes.stream()
                .map(fix -> Pattern.compile(fix, Pattern.CASE_INSENSITIVE))
                .filter(fix -> steps.stream().anyMatch(step -> fix.matcher(step).find()))
                .count();
    }
}
