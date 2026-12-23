package io.github.khaledx5.incidentassistant.incident.application;

/** A model gave an answer that cannot be shown to an engineer. Asking again would most likely not help. */
public class UnusableAnswerException extends RuntimeException {

    public UnusableAnswerException(String message, Throwable cause) {
        super(message, cause);
    }
}
