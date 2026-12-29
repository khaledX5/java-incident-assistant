package io.github.khaledx5.incidentassistant.incident.infrastructure.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import java.util.List;
import java.util.stream.IntStream;

/** The data part of the prompt. */
record DiagnosisQuestion(AlertFacts alert, List<Source> sources) {

    static DiagnosisQuestion of(Alert alert, List<Evidence> evidence) {
        AlertFacts facts =
                new AlertFacts(alert.name(), alert.service(), alert.severity(), alert.summary(), alert.description());
        List<Source> sources = IntStream.range(0, evidence.size())
                .mapToObj(index -> Source.of(index + 1, evidence.get(index)))
                .toList();
        return new DiagnosisQuestion(facts, sources);
    }

    record AlertFacts(String name, String service, String severity, String summary, String description) {}

    /** @param amendment true or null, so that nothing is added to the prompt when there is no amendment */
    record Source(
            int number,
            String title,
            String section,
            String text,
            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean amendment) {

        private static Source of(int number, Evidence passage) {
            return new Source(
                    number, passage.title(), passage.section(), passage.text(), passage.amendment() ? true : null);
        }
    }
}
