package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import java.util.List;
import java.util.Optional;

/** Looks up what the team already knew about a problem when it began: a later change is left out. */
public interface EvidenceSearch {

    /**
     * The document that fits the alert best, as passages in reading order, followed by its amendments. It may
     * still have little to do with the alert.
     *
     * <p>No other document: in the answer evaluation the model mixed passages of several into one story,
     * also when none of them was about the alert.
     */
    List<Evidence> findFor(Alert alert);

    /**
     * The passage that fits the alert best among all other documents, not counting amendments of the given one.
     * Meant for the engineer and never for the model, see {@link #findFor}.
     */
    Optional<Evidence> findElsewhere(Alert alert, String documentId);
}
