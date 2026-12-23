package io.github.khaledx5.incidentassistant.incident.application;

/** The alert was not accepted because the queue could not be reached in time. */
public class AlertNotQueuedException extends RuntimeException {

    public AlertNotQueuedException(String fingerprint, Throwable cause) {
        super("Could not queue alert " + fingerprint, cause);
    }
}
