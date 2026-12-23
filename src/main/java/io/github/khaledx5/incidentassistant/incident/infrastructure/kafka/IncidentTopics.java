package io.github.khaledx5.incidentassistant.incident.infrastructure.kafka;

/** Names of the Kafka topics the incident module uses. */
final class IncidentTopics {

    /** Alerts waiting to be diagnosed, keyed by fingerprint. */
    static final String ALERTS = "alerts.fired";

    /** Results of finished diagnoses, keyed by incident id. */
    static final String DIAGNOSED = "incidents.diagnosed";

    private IncidentTopics() {}
}
