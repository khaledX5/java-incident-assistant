package io.github.khaledx5.incidentassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.incident.application.Diagnostician;
import io.github.khaledx5.incidentassistant.incident.application.EvidenceSearch;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Has the real chat model diagnose the labelled alerts and writes the scores and every answer to
 * {@code target/answer-evaluation.md}.
 *
 * <p>Not part of the build, because it needs a running Ollama with the configured model. Its name keeps it
 * out; run it after a change to the prompt, the model or the gate:
 *
 * <pre>./mvnw test -Dtest=AnswerEvaluation</pre>
 *
 * <p>A pattern only proves that the right words are there. Read the answers as well.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.kafka.listener.auto-startup=false", "spring.kafka.admin.auto-create=false"})
@Import(PostgresTestConfiguration.class)
class AnswerEvaluation {

    private static final Path REPORT = Path.of("target", "answer-evaluation.md");

    @Autowired
    private DocumentIndexer indexer;

    @Autowired
    private EvidenceSearch evidenceSearch;

    @Autowired
    private Diagnostician diagnostician;

    @Value("${spring.ai.ollama.chat.model}")
    private String model;

    @Test
    void diagnosesCoveredAlertsAndRefusesTheOthers() throws IOException {
        // A run that breaks off must not leave the report of an older one behind.
        Files.deleteIfExists(REPORT);
        EvaluationData.documents().forEach(indexer::index);
        List<Result> covered = diagnose(EvaluationData.alerts().stream().filter(LabelledAlert::isCovered));
        List<Result> uncovered = diagnose(EvaluationData.alerts().stream().filter(alert -> !alert.isCovered()));
        List<Result> nearMisses = diagnose(EvaluationData.nearMisses().stream());

        Files.writeString(REPORT, report(covered, uncovered, nearMisses));

        assertThat(uncovered).as("alerts no document covers").allMatch(Result::isRefused);
    }

    private List<Result> diagnose(Stream<LabelledAlert> alerts) {
        return alerts.map(this::diagnose).toList();
    }

    private Result diagnose(LabelledAlert alert) {
        // Searched once more only for the report: an answer cannot be better than what the model was shown.
        List<String> passages = evidenceSearch.findFor(alert.toAlert()).stream()
                .map(passage -> passage.documentId() + "#" + passage.section())
                .toList();
        long start = System.nanoTime();
        Conclusion conclusion = diagnostician.diagnose(alert.toAlert());
        return new Result(alert, passages, conclusion, Duration.ofNanos(System.nanoTime() - start));
    }

    private String report(List<Result> covered, List<Result> uncovered, List<Result> nearMisses) {
        String scores = Stream.of(
                        score("Covered: diagnosed", covered, Result::isDiagnosed),
                        score("Covered: cause cites the right document", covered, Result::citesTheRightDocument),
                        score("Covered: right cause", covered, Result::hasTheRightCause),
                        score("Covered: right fix", covered, Result::hasTheRightFix),
                        score("Covered: all of these", covered, Result::isRight),
                        score("Not covered: refused", uncovered, Result::isRefused),
                        score("Near miss: refused", nearMisses, Result::isRefused))
                .collect(Collectors.joining("\n"));
        String answers = Stream.of(covered, uncovered, nearMisses)
                .flatMap(List::stream)
                .map(Result::describe)
                .collect(Collectors.joining("\n"));
        return """
                ## Answer evaluation of %s

                | Check | Alerts |
                | --- | --- |
                %s

                ## Answers

                %s""".formatted(model, scores, answers);
    }

    private static String score(String check, List<Result> results, Predicate<Result> passes) {
        return "| %s | %d of %d |"
                .formatted(check, results.stream().filter(passes).count(), results.size());
    }

    private record Result(LabelledAlert alert, List<String> passages, Conclusion conclusion, Duration took) {

        boolean isDiagnosed() {
            return conclusion.status() == IncidentStatus.DIAGNOSED;
        }

        boolean isRefused() {
            return conclusion.status() == IncidentStatus.NOT_ENOUGH_EVIDENCE;
        }

        boolean citesTheRightDocument() {
            return isDiagnosed()
                    && conclusion.diagnosis().cause().citations().stream()
                            .anyMatch(citation -> citation.documentId().equals(alert.expected()));
        }

        boolean hasTheRightCause() {
            return isDiagnosed()
                    && alert.explains(conclusion.diagnosis().cause().text());
        }

        boolean hasTheRightFix() {
            return isDiagnosed()
                    && conclusion.diagnosis().nextSteps().stream().anyMatch(step -> alert.fixes(step.text()));
        }

        boolean isRight() {
            return citesTheRightDocument() && hasTheRightCause() && hasTheRightFix();
        }

        String describe() {
            String heading = String.format(
                    Locale.ROOT,
                    "### %s: %s%s, %.1f s\n\nPassages: %s\n",
                    alert.name(),
                    conclusion.status(),
                    alert.isCovered() && !isRight() ? " (wrong)" : "",
                    took.toMillis() / 1000.0,
                    String.join(", ", passages));
            return isDiagnosed() ? heading + describe(conclusion.diagnosis()) : heading;
        }

        private static String describe(Diagnosis diagnosis) {
            return Stream.concat(Stream.of(diagnosis.cause()), diagnosis.nextSteps().stream())
                    .map(statement -> "- " + statement.text() + " " + sources(statement))
                    .collect(Collectors.joining("\n", "\n", "\n"));
        }

        private static String sources(Diagnosis.Statement statement) {
            return statement.citations().stream()
                    .map(citation -> citation.documentId() + "#" + citation.section())
                    .toList()
                    .toString();
        }
    }
}
