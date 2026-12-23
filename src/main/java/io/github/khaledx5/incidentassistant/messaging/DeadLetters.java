package io.github.khaledx5.incidentassistant.messaging;

/** Naming rule for dead-letter topics. */
public final class DeadLetters {

    private static final String SUFFIX = "-dlt";

    private DeadLetters() {}

    /** The topic that keeps the messages of {@code topic} that could not be handled. */
    public static String topicFor(String topic) {
        return topic + SUFFIX;
    }
}
