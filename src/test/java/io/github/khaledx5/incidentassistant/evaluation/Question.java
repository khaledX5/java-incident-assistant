package io.github.khaledx5.incidentassistant.evaluation;

import java.util.List;

/**
 * A question with the answer a person would point to.
 *
 * @param expected the sections that answer it, as {@code document-id#section}; empty when the sample
 *     documents have no answer
 */
record Question(Kind kind, String question, List<String> expected) {

    enum Kind {
        /** Contains an error code or a name that has to match exactly. */
        EXACT_TOKEN,
        /** Describes the problem in other words than the document does. */
        DESCRIBED,
        /** Nothing in the documents answers it, so the right diagnosis is "not enough evidence". */
        NOT_COVERED
    }
}
