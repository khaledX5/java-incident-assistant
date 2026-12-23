package io.github.khaledx5.incidentassistant.messaging;

/** The broker did not confirm a message in time. It may still have arrived, so consumers must accept repeats. */
public class MessageNotSentException extends RuntimeException {

    public MessageNotSentException(String topic, String key, Throwable cause) {
        super("The broker did not confirm message " + key + " on " + topic, cause);
    }
}
