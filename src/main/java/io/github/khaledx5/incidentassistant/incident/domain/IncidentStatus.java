package io.github.khaledx5.incidentassistant.incident.domain;

/** How far the diagnosis of an incident is. */
public enum IncidentStatus {
    /** There is no result yet. */
    PENDING,
    /** There is a likely cause with next steps. */
    DIAGNOSED,
    /** The runbooks and postmortems say too little about the alert to diagnose it. */
    NOT_ENOUGH_EVIDENCE,
    /** The model answered, but not with something that can be shown to an engineer. */
    ANSWER_REJECTED
}
