package io.github.khaledx5.incidentassistant.incident.domain;

/**
 * A passage of a runbook or postmortem that may explain an alert.
 *
 * @param section the headings above the passage
 * @param similarity how close its meaning is to the alert, at most 1
 */
public record Evidence(String documentId, String title, String section, String text, double similarity) {}
