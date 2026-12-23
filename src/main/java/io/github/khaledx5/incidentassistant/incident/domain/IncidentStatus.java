package io.github.khaledx5.incidentassistant.incident.domain;

/** How far the diagnosis of an incident is. */
public enum IncidentStatus {
    /** There is no result yet. */
    PENDING,
    /** The runbooks and postmortems say too little about the alert to diagnose it. */
    NOT_ENOUGH_EVIDENCE
}
