package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import java.util.List;

/** Looks up what the team already knows about a problem. */
public interface EvidenceSearch {

    /** The passages that fit the alert best, the best one first. They may still have little to do with it. */
    List<Evidence> findFor(Alert alert);
}
