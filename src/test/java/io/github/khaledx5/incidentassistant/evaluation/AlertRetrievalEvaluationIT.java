package io.github.khaledx5.incidentassistant.evaluation;

import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import io.github.khaledx5.incidentassistant.knowledge.application.KnowledgeSearch;
import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.SearchQuery;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Tells a wrong answer that comes from the search apart from one that comes from the model: searches for
 * every labelled alert without asking the model, and writes to {@code target/alert-retrieval.md} at which
 * rank the passages were that a right answer needs, and how far behind the next document was.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.kafka.listener.auto-startup=false", "spring.kafka.admin.auto-create=false"})
@Import(PostgresTestConfiguration.class)
class AlertRetrievalEvaluationIT {

    private static final Path REPORT = Path.of("target", "alert-retrieval.md");

    /** More than all sample documents have, so that a passage is found at any rank. */
    private static final int EVERYTHING = 200;

    @Autowired
    private DocumentIndexer indexer;

    @Autowired
    private KnowledgeSearch search;

    @Test
    void putsTheRightDocumentFirst() throws IOException {
        EvaluationData.indexDocuments(indexer);
        List<Ranking> alerts = Stream.concat(EvaluationData.alerts().stream(), EvaluationData.nearMisses().stream())
                .map(this::rank)
                .toList();

        Files.writeString(REPORT, report(alerts));

        assertSoftly(softly -> alerts.stream()
                .filter(ranking -> ranking.alert().isCovered())
                .forEach(ranking -> softly.assertThat(ranking.first().documentId())
                        .as("first document for " + ranking.alert().name())
                        .isEqualTo(ranking.alert().expected())));
    }

    /**
     * The model is shown only the first of them. This keeps the reason visible: the search does find both, but
     * with both in the prompt the model rarely solved both problems, and explained alerts it has to refuse.
     */
    @Test
    void findsBothDocumentsOfAnAlertWithTwoProblems() {
        EvaluationData.indexDocuments(indexer);

        assertSoftly(softly -> EvaluationData.splitAlerts()
                .forEach(alert -> softly.assertThat(searchFor(alert.toAlert()).stream()
                                .map(FoundChunk::documentId)
                                .distinct()
                                .limit(2))
                        .as("first two documents for " + alert.name())
                        .containsExactlyInAnyOrderElementsOf(alert.expected())));
    }

    private List<FoundChunk> searchFor(Alert alert) {
        return search.search(new SearchQuery(alert.text(), Optional.empty(), EVERYTHING, alert.startsAt()));
    }

    private Ranking rank(LabelledAlert alert) {
        return new Ranking(alert, searchFor(alert.toAlert()));
    }

    private static String report(List<Ranking> alerts) {
        return """
                ## Retrieval for the labelled alerts

                Ranks count passages of all documents. The lead is how much more similar the first document is
                than the next one.

                | Alert | Diagnosis | Mitigation | First document | Similarity | Next document | Lead |
                | --- | --- | --- | --- | --- | --- | --- |
                %s
                """.formatted(alerts.stream().map(Ranking::row).collect(Collectors.joining("\n")));
    }

    private record Ranking(LabelledAlert alert, List<FoundChunk> found) {

        FoundChunk first() {
            return found.getFirst();
        }

        String row() {
            FoundChunk next = found.stream()
                    .filter(chunk -> !chunk.documentId().equals(first().documentId()))
                    .findFirst()
                    .orElseThrow();
            return String.format(
                    Locale.ROOT,
                    "| %s | %s | %s | %s | %.2f | %s | %.2f |",
                    alert.name(),
                    rankOf("Diagnosis"),
                    rankOf("Mitigation"),
                    first().documentId(),
                    similarityOf(first()),
                    next.documentId(),
                    similarityOf(first()) - similarityOf(next));
        }

        /** The best passage of a document stands for all of it, as it does for the evidence gate. */
        private double similarityOf(FoundChunk chunk) {
            return found.stream()
                    .filter(other -> other.documentId().equals(chunk.documentId()))
                    .mapToDouble(FoundChunk::similarity)
                    .max()
                    .orElseThrow();
        }

        private String rankOf(String section) {
            if (!alert.isCovered()) {
                return "-";
            }
            OptionalInt index = IntStream.range(0, found.size())
                    .filter(i -> found.get(i).documentId().equals(alert.expected())
                            && found.get(i).section().equals(section))
                    .findFirst();
            return index.isPresent() ? String.valueOf(index.getAsInt() + 1) : "not found";
        }
    }
}
