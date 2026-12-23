package io.github.khaledx5.incidentassistant.incident.domain;

/** A claim names no source, or one that was not part of the evidence. */
public class InvalidCitationException extends RuntimeException {

    public InvalidCitationException(String message) {
        super(message);
    }
}
