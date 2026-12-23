package io.github.khaledx5.incidentassistant.incident.domain;

/** How far the diagnosis of an incident is. */
public enum IncidentStatus {
    /** There is no result yet. */
    PENDING,
    /** There is a likely cause with next steps. */
    DIAGNOSED,
    /** The runbooks and postmortems say too little about the alert to diagnose it. */
    NOT_ENOUGH_EVIDENCE,
    /**
     * The model answered, but not with something that can be shown to an engineer: it was unreadable, or it
     * made a claim without a source or with one it was never given.
     */
    ANSWER_REJECTED
}
