package io.github.khaledx5.incidentassistant.evaluation;

import java.util.List;

/**
 * How well a search did on a set of questions.
 *
 * @param recall share of the expected sections that were in the first {@link #RECALL_DEPTH} results
 * @param meanReciprocalRank 1 when the first result is always an expected one, 0.5 when it is always
 *     the second, and so on
 */
record RetrievalScore(double recall, double meanReciprocalRank) {

    static final int RECALL_DEPTH = 5;

    /** The results of one question. */
    record Answer(List<String> expected, List<String> found) {

        double recall() {
            List<String> top = found.stream().limit(RECALL_DEPTH).toList();
            return (double) expected.stream().filter(top::contains).count() / expected.size();
        }

        double reciprocalRank() {
            for (int index = 0; index < found.size(); index++) {
                if (expected.contains(found.get(index))) {
                    return 1.0 / (index + 1);
                }
            }
            return 0;
        }
    }

    static RetrievalScore of(List<Answer> answers) {
        if (answers.isEmpty()) {
            throw new IllegalArgumentException("There is nothing to score");
        }
        return new RetrievalScore(
                answers.stream().mapToDouble(Answer::recall).average().orElseThrow(),
                answers.stream().mapToDouble(Answer::reciprocalRank).average().orElseThrow());
    }
}
