package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import java.util.List;

/** Looks up what the team already knows about a problem. */
public interface EvidenceSearch {

    /**
     * The document that fits the alert best, as passages in reading order, followed by its amendments. It may
     * still have little to do with the alert.
     *
     * <p>No other document: in the answer evaluation the model mixed passages of several into one story,
     * also when none of them was about the alert.
     */
    List<Evidence> findFor(Alert alert);
}
