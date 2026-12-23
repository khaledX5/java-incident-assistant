package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;

/** Hands an alert over to be diagnosed in the background. */
public interface AlertPublisher {

    /**
     * Returns once the alert is safely queued.
     *
     * @throws AlertNotQueuedException when it could not be queued; sending it again is safe
     */
    void publish(Alert alert);
}
