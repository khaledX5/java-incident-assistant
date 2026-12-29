package io.github.khaledx5.incidentassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import io.github.khaledx5.incidentassistant.knowledge.domain.MarkdownChunker;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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

    /** Otherwise the evaluation would ask for something that a model may not know. */
    @Test
    void expectsOnlyCausesAndFixesThatTheDocumentsMention() {
        Map<String, String> documents = EvaluationData.documents().stream()
                .collect(Collectors.toMap(KnowledgeDocument::id, KnowledgeDocument::content));

        assertThat(EvaluationData.alerts()).filteredOn(LabelledAlert::isCovered).allSatisfy(alert -> {
            assertThat(alert.explains(documents.get(alert.expected()))).isTrue();
            assertThat(alert.fixes(documents.get(alert.expected()))).isTrue();
        });
    }

    @Test
    void expectsOnlyFixesOfBothDocumentsForAlertsThatNeedTwo() {
        Map<String, String> documents = EvaluationData.documents().stream()
                .collect(Collectors.toMap(KnowledgeDocument::id, KnowledgeDocument::content));

        assertThat(EvaluationData.splitAlerts()).isNotEmpty().allSatisfy(alert -> {
            assertThat(alert.expected()).hasSize(2);
            assertThat(alert.fixedBy(
                            alert.expected().stream().map(documents::get).toList()))
                    .as(alert.name())
                    .isEqualTo(2);
        });
    }

    @Test
    void tellsTheNewFixFromTheOneItReplaces() {
        Map<String, String> documents = EvaluationData.documents().stream()
                .collect(Collectors.toMap(KnowledgeDocument::id, KnowledgeDocument::content));

        assertThat(EvaluationData.amendments()).isNotEmpty().allSatisfy(amendment -> {
            LabelledAlert alert = amendment.findAlert(EvaluationData.alerts());
            assertThat(alert.expected()).isEqualTo(amendment.amends());
            assertThat(alert.fixes(amendment.content())).isTrue();
            assertThat(alert.fixes(documents.get(amendment.amends()))).isFalse();
            assertThat(amendment.repeatsOldFix(documents.get(amendment.amends())))
                    .isTrue();
            assertThat(amendment.repeatsOldFix(amendment.content())).isFalse();
        });
    }

    private static Stream<String> sectionsOf(KnowledgeDocument document, MarkdownChunker chunker) {
        return chunker.chunk(document.content()).stream().map(chunk -> document.id() + "#" + chunk.section());
    }
}
