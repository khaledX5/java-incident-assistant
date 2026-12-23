package io.github.khaledx5.incidentassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import io.github.khaledx5.incidentassistant.knowledge.domain.MarkdownChunker;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** A typo in a label would count as a bad search result, so the labels are checked on their own. */
class EvaluationDataTest {

    @Test
    void expectsOnlySectionsThatExist() {
        MarkdownChunker chunker = new MarkdownChunker(700);
        List<String> sections = EvaluationData.documents().stream()
                .flatMap(document -> sectionsOf(document, chunker))
                .toList();

        assertThat(EvaluationData.questions())
                .flatExtracting(Question::expected)
                .isNotEmpty()
                .isSubsetOf(sections);
    }

    @Test
    void hasThirtyDifferentQuestions() {
        assertThat(EvaluationData.questions())
                .hasSize(30)
                .extracting(Question::question)
                .doesNotHaveDuplicates();
    }

    @Test
    void onlyUncoveredQuestionsHaveNoAnswer() {
        assertThat(EvaluationData.questions())
                .allSatisfy(question -> assertThat(question.expected().isEmpty())
                        .isEqualTo(question.kind() == Question.Kind.NOT_COVERED));
    }

    private static Stream<String> sectionsOf(KnowledgeDocument document, MarkdownChunker chunker) {
        return chunker.chunk(document.content()).stream().map(chunk -> document.id() + "#" + chunk.section());
    }
}
