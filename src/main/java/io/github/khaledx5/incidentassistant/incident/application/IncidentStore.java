package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import java.util.UUID;

/** Keeps incidents. */
public interface IncidentStore {

    /**
     * The incident this alert belongs to: the stored one when the alert is a repeat, otherwise a new
     * one. Two alerts belong to the same incident when both fingerprint and start are the same.
     */
    Incident open(Alert alert);

    /** Records how the diagnosis of an incident ended. */
    void conclude(UUID incidentId, IncidentStatus result);
}
