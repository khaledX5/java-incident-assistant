package io.github.khaledx5.incidentassistant.incident.domain;

import java.util.List;
import java.util.stream.IntStream;

/**
 * The likely cause of an incident and what to do about it. Stored as JSON, so renaming a part of it
 * needs a migration.
 *
 * @param nextSteps what to do, the first step first
 */
public record Diagnosis(Statement cause, List<Statement> nextSteps) {

    public Diagnosis {
        nextSteps = List.copyOf(nextSteps);
    }

    /** Replaces the numbers of the sources by the passages they stand for. */
    public static Diagnosis of(ModelAnswer.Explanation explanation, List<Evidence> evidence) {
        return new Diagnosis(
                Statement.of(explanation.cause(), evidence),
                explanation.nextSteps().stream()
                        .map(step -> Statement.of(step, evidence))
                        .toList());
    }

    /** One thing the diagnosis says and where it comes from. */
    public record Statement(String text, List<Citation> citations) {

        public Statement {
            citations = List.copyOf(citations);
        }

        private static Statement of(Claim claim, List<Evidence> evidence) {
            List<Citation> citations = IntStream.rangeClosed(1, evidence.size())
                    .filter(claim.sources()::contains)
                    .mapToObj(number -> Citation.of(evidence.get(number - 1)))
                    .distinct()
                    .toList();
            return new Statement(claim.text(), citations);
        }
    }

    /**
     * Points to a passage. Names it instead of using its id, because indexing the document again gives
     * its passages new ids.
     */
    public record Citation(String documentId, String title, String section) {

        private static Citation of(Evidence passage) {
            return new Citation(passage.documentId(), passage.title(), passage.section());
        }
    }
}
