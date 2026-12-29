package io.github.khaledx5.incidentassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.incident.application.Diagnostician;
import io.github.khaledx5.incidentassistant.incident.application.EvidenceSearch;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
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
        EvaluationData.indexDocuments(indexer);
        List<Result> covered = diagnose(EvaluationData.alerts().stream().filter(LabelledAlert::isCovered));
        List<Result> uncovered = diagnose(EvaluationData.alerts().stream().filter(alert -> !alert.isCovered()));
        List<Result> nearMisses = diagnose(EvaluationData.nearMisses().stream());

        List<SplitResult> split = EvaluationData.splitAlerts().stream()
                .map(alert ->
                        new SplitResult(alert, shownFor(alert.toAlert()), diagnostician.diagnose(alert.toAlert())))
                .toList();

        // Last, because the amendments change what the alerts above are expected to be answered with.
        EvaluationData.amendments().forEach(amendment -> indexer.index(amendment.toDocument(), Instant.EPOCH));
        List<AmendedResult> amended = EvaluationData.amendments().stream()
                .map(amendment -> new AmendedResult(amendment, diagnose(amendment.findAlert(EvaluationData.alerts()))))
                .toList();

        Files.writeString(REPORT, report(covered, uncovered, nearMisses, split, amended));

        assertThat(uncovered).as("alerts no document covers").allMatch(Result::isRefused);
    }

    private List<Result> diagnose(Stream<LabelledAlert> alerts) {
        return alerts.map(this::diagnose).toList();
    }

    private Result diagnose(LabelledAlert alert) {
        // Searched once more only for the report: an answer cannot be better than what the model was shown.
        List<String> passages = shownFor(alert.toAlert());
        long start = System.nanoTime();
        Conclusion conclusion = diagnostician.diagnose(alert.toAlert());
        return new Result(alert, passages, conclusion, Duration.ofNanos(System.nanoTime() - start));
    }

    private List<String> shownFor(Alert alert) {
        return evidenceSearch.findFor(alert).stream()
                .map(passage -> passage.documentId() + "#" + passage.section())
                .toList();
    }

    private String report(
            List<Result> covered,
            List<Result> uncovered,
            List<Result> nearMisses,
            List<SplitResult> split,
            List<AmendedResult> amended) {
        String scores = Stream.of(
                        score("Covered: diagnosed", covered, Result::isDiagnosed),
                        score("Covered: cause cites the right document", covered, Result::citesTheRightDocument),
                        score("Covered: right cause", covered, Result::hasTheRightCause),
                        score("Covered: right fix", covered, Result::hasTheRightFix),
                        score("Covered: all of these", covered, Result::isRight),
                        score("Not covered: refused", uncovered, Result::isRefused),
                        score("Near miss: refused", nearMisses, Result::isRefused),
                        score("Two problems: both solved", split, result -> result.fixed() == 2),
                        score("Two problems: at least one solved", split, result -> result.fixed() > 0),
                        score("Amended document: new fix", amended, AmendedResult::hasTheNewFix),
                        score("Amended document: new fix without the old one", amended, AmendedResult::isRight))
                .collect(Collectors.joining("\n"));
        String answers = Stream.of(
                        Stream.of(covered, uncovered, nearMisses)
                                .flatMap(List::stream)
                                .map(Result::describe),
                        split.stream().map(SplitResult::describe),
                        amended.stream().map(AmendedResult::describe))
                .flatMap(descriptions -> descriptions)
                .collect(Collectors.joining("\n"));
        return """
                ## Answer evaluation of %s

                | Check | Alerts |
                | --- | --- |
                %s

                ## Answers

                %s""".formatted(model, scores, answers);
    }

    private static <T> String score(String check, List<T> results, Predicate<T> passes) {
        return "| %s | %d of %d |"
                .formatted(check, results.stream().filter(passes).count(), results.size());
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

    private record SplitResult(SplitAlert alert, List<String> passages, Conclusion conclusion) {

        long fixed() {
            return conclusion.diagnosis() == null
                    ? 0
                    : alert.fixedBy(conclusion.diagnosis().nextSteps().stream()
                            .map(Diagnosis.Statement::text)
                            .toList());
        }

        String describe() {
            String heading = "### %s: %s, %d of 2 solved\n\nPassages: %s\n"
                    .formatted(alert.name(), conclusion.status(), fixed(), String.join(", ", passages));
            return conclusion.diagnosis() == null
                    ? heading
                    : heading + AnswerEvaluation.describe(conclusion.diagnosis());
        }
    }

    private record AmendedResult(Amendment amendment, Result result) {

        boolean hasTheNewFix() {
            return result.hasTheRightFix();
        }

        boolean isRight() {
            return hasTheNewFix()
                    && result.conclusion().diagnosis().nextSteps().stream()
                            .noneMatch(step -> amendment.repeatsOldFix(step.text()));
        }

        String describe() {
            return "Amended%s. %s".formatted(isRight() ? "" : " (wrong)", result.describe());
        }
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
            return isDiagnosed() ? heading + AnswerEvaluation.describe(conclusion.diagnosis()) : heading;
        }
    }
}
