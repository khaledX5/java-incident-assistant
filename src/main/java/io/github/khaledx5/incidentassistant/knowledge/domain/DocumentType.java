package io.github.khaledx5.incidentassistant.knowledge.domain;

/** What kind of knowledge a document holds. */
public enum DocumentType {
    /** Steps to follow when something known goes wrong. */
    RUNBOOK,
    /** The write-up of an incident that already happened. */
    POSTMORTEM
}
