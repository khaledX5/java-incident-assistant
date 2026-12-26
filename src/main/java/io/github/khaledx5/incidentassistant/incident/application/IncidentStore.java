package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.MissingRunbook;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Keeps incidents. */
public interface IncidentStore {

    /**
     * The incident this alert belongs to: the stored one when the alert is a repeat, otherwise a new
     * one. Two alerts belong to the same incident when both fingerprint and start are the same.
     */
    Incident open(Alert alert);

    /**
     * Stores how the diagnosis ended, unless there is a result already: Kafka can hand an alert to a second
     * consumer while the first one is still waiting for the model.
     *
     * @return the incident with the result that counts
     */
    Incident conclude(UUID incidentId, Conclusion conclusion);

    /** Remembers that other systems were told how the diagnosis ended. */
    void markAnnounced(UUID incidentId);

    Optional<Incident> find(UUID incidentId);

    /** The incidents that arrived last, the newest first. */
    List<Incident> latest(int limit);

    /**
     * The alerts that were refused for lack of evidence, the most repeated first. Alerts with the same name and
     * service count as one. An alert is left out once a later incident of it was diagnosed.
     */
    List<MissingRunbook> missingRunbooks(int limit);
}
