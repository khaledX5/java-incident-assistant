package io.github.khaledx5.incidentassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.evaluation.Question.Kind;
import io.github.khaledx5.incidentassistant.evaluation.RetrievalScore.Answer;
import io.github.khaledx5.incidentassistant.knowledge.application.ChunkSearch;
import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import io.github.khaledx5.incidentassistant.knowledge.application.Embedder;
import io.github.khaledx5.incidentassistant.knowledge.application.KnowledgeSearch;
import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.SearchQuery;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Asks the 30 labelled questions with the real embedding model and a real PostgreSQL, and writes the
 * scores of each kind of search to {@code target/retrieval-evaluation.md}. Fails when hybrid search gets
 * worse than its limits, or worse than searching by meaning alone. Kafka is not needed.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.kafka.listener.auto-startup=false", "spring.kafka.admin.auto-create=false"})
@Import(PostgresTestConfiguration.class)
class RetrievalEvaluationIT {

    private static final Path REPORT = Path.of("target", "retrieval-evaluation.md");
    private static final int DEPTH = 10;

    /**
     * Hybrid search scored 0.90 and 0.81 when these were set. One of the 25 questions is worth 0.04, so
     * there is room for one of them to slip but not for two. Raise the limits when the search improves.
     */
    private static final double MIN_RECALL = 0.85;

    private static final double MIN_MEAN_RECIPROCAL_RANK = 0.75;

    @Autowired
    private DocumentIndexer indexer;

    @Autowired
    private Embedder embedder;

    @Autowired
    private ChunkSearch chunks;

    @Autowired
    private KnowledgeSearch hybrid;

    @Test
    void hybridSearchKeepsItsQuality() throws IOException {
        EvaluationData.indexDocuments(indexer);

        Map<String, List<Result>> resultsByMode = new LinkedHashMap<>();
        resultsByMode.put("Meaning only", ask(this::byMeaning));
        resultsByMode.put("Words only", ask(this::byWords));
        resultsByMode.put("Hybrid", ask(this::byBoth));

        Files.writeString(REPORT, report(resultsByMode));
        RetrievalScore hybridScore = score(resultsByMode.get("Hybrid"));
        RetrievalScore meaningScore = score(resultsByMode.get("Meaning only"));
        assertThat(hybridScore.recall())
                .as("recall@5 of hybrid search")
                .isGreaterThanOrEqualTo(MIN_RECALL)
                .isGreaterThanOrEqualTo(meaningScore.recall());
        assertThat(hybridScore.meanReciprocalRank())
                .as("MRR@10 of hybrid search")
                .isGreaterThanOrEqualTo(MIN_MEAN_RECIPROCAL_RANK)
                .isGreaterThanOrEqualTo(meaningScore.meanReciprocalRank());
    }

    private List<FoundChunk> byMeaning(String question) {
        float[] embedding = embedder.embed(List.of(question)).getFirst();
        return chunks.byMeaning(embedding, Optional.empty(), DEPTH, Instant.EPOCH);
    }

    private List<FoundChunk> byWords(String question) {
        return chunks.byWords(
                question, embedder.embed(List.of(question)).getFirst(), Optional.empty(), DEPTH, Instant.EPOCH);
    }

    private List<FoundChunk> byBoth(String question) {
        return hybrid.search(new SearchQuery(question, Optional.empty(), DEPTH, Instant.EPOCH));
    }

    private static List<Result> ask(Function<String, List<FoundChunk>> search) {
        return EvaluationData.questions().stream()
                .filter(question -> question.kind() != Kind.NOT_COVERED)
                .map(question -> new Result(question, answer(question, search)))
                .toList();
    }

    private static Answer answer(Question question, Function<String, List<FoundChunk>> search) {
        List<String> found = search.apply(question.question()).stream()
                .map(chunk -> chunk.documentId() + "#" + chunk.section())
                .toList();
        return new Answer(question.expected(), found);
    }

    private static String report(Map<String, List<Result>> resultsByMode) {
        StringBuilder report = new StringBuilder("""
                ## Retrieval evaluation

                | Search | Questions | Recall@5 | MRR@10 |
                | --- | --- | --- | --- |
                """);
        resultsByMode.forEach((mode, results) -> {
            appendRow(report, mode, "all", results);
            appendRow(report, mode, "exact token", ofKind(results, Kind.EXACT_TOKEN));
            appendRow(report, mode, "described", ofKind(results, Kind.DESCRIBED));
        });
        report.append("\nQuestions where hybrid search has no expected section in the first five:\n\n");
        resultsByMode.get("Hybrid").stream()
                .filter(result -> result.answer().recall() == 0)
                .forEach(result ->
                        report.append("- ").append(result.question().question()).append('\n'));
        return report.toString();
    }

    private static void appendRow(StringBuilder report, String mode, String questions, List<Result> results) {
        RetrievalScore score = score(results);
        report.append(String.format(
                Locale.ROOT,
                "| %s | %s | %.2f | %.2f |\n",
                mode,
                questions,
                score.recall(),
                score.meanReciprocalRank()));
    }

    private static List<Result> ofKind(List<Result> results, Kind kind) {
        return results.stream()
                .filter(result -> result.question().kind() == kind)
                .toList();
    }

    private static RetrievalScore score(List<Result> results) {
        return RetrievalScore.of(results.stream().map(Result::answer).toList());
    }

    private record Result(Question question, Answer answer) {}
}
