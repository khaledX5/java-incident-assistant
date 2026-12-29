package io.github.khaledx5.incidentassistant.incident.domain;

import java.util.List;

/**
 * The likely cause of an incident and what to do about it. Stored as JSON, so renaming a part of it
 * needs a migration.
 *
 * @param nextSteps what to do, the first step first
 * @param alsoCheck another document that fits the alert as well or nearly as well, or null. The model has not seen it, so
 *     nothing in the diagnosis rests on it. Null as well in diagnoses that were stored before this existed.
 * @param conflicts the passages that write the same section in different ways while none of them is newer. The
 *     model has seen them all, so a person has to decide which one is valid. Usually empty.
 */
public record Diagnosis(Statement cause, List<Statement> nextSteps, Reference alsoCheck, List<Citation> conflicts) {

    public Diagnosis {
        nextSteps = List.copyOf(nextSteps);
        // Missing in diagnoses that were stored before this existed.
        conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
    }

    /**
     * Replaces the numbers of the sources by the passages they stand for.
     *
     * <p>This proves that a source exists, not that it says what the claim says. One wrong number is enough
     * to refuse the whole explanation: whoever invents one source cannot be trusted with the others.
     *
     * @throws InvalidCitationException when a claim has no source or one that is not in the evidence
     */
    public static Diagnosis of(ModelAnswer.Explanation explanation, List<Evidence> evidence) {
        return new Diagnosis(
                Statement.of(explanation.cause(), evidence),
                explanation.nextSteps().stream()
                        .map(step -> Statement.of(step, evidence))
                        .toList(),
                null,
                evidence.stream()
                        .filter(Evidence::contested)
                        .map(Citation::of)
                        .distinct()
                        .toList());
    }

    public Diagnosis withAlsoCheck(Evidence other) {
        return new Diagnosis(cause, nextSteps, new Reference(other.documentId(), other.title()), conflicts);
    }

    /** Points to a document as a whole. */
    public record Reference(String documentId, String title) {}

    /** One thing the diagnosis says and where it comes from. */
    public record Statement(String text, List<Citation> citations) {

        public Statement {
            citations = List.copyOf(citations);
        }

        private static Statement of(Claim claim, List<Evidence> evidence) {
            if (claim.sources().isEmpty()) {
                throw new InvalidCitationException("No source given for: " + claim.text());
            }
            List<Citation> citations = claim.sources().stream()
                    .sorted()
                    .map(number -> Citation.of(passage(number, evidence)))
                    .distinct()
                    .toList();
            return new Statement(claim.text(), citations);
        }

        private static Evidence passage(int number, List<Evidence> evidence) {
            if (number < 1 || number > evidence.size()) {
                throw new InvalidCitationException(
                        "Source " + number + " does not exist, there are " + evidence.size());
            }
            return evidence.get(number - 1);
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
