package io.github.khaledx5.incidentassistant.incident.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A problem that monitoring noticed.
 *
 * @param fingerprint identifies the alert by its labels; the same alert has the same fingerprint each
 *     time it fires
 * @param name name of the alerting rule, such as {@code KafkaConsumerLagHigh}
 * @param service the service that has the problem, or null when the alert does not name one
 * @param severity how bad it is in the words of the alerting rule, or null
 * @param summary one line for a person, or null
 * @param description more detail, or null
 * @param startsAt when it began to fire. Kept in microseconds, which is what PostgreSQL stores, so that
 *     an alert equals itself after it was saved.
 */
public record Alert(
        String fingerprint,
        String name,
        String service,
        String severity,
        String summary,
        String description,
        Instant startsAt) {

    /** Far longer than any useful alert, and short enough to leave a model room for the sources. */
    static final int MAX_TEXT_LENGTH = 2_000;

    public Alert {
        fingerprint = required(fingerprint, "fingerprint");
        name = required(name, "name");
        service = optional(service);
        severity = optional(severity);
        summary = optional(summary);
        description = optional(description);
        if (startsAt == null) {
            throw new IllegalArgumentException("startsAt must not be missing");
        }
        startsAt = startsAt.truncatedTo(ChronoUnit.MICROS);
    }

    /** What the alert says about the problem, the most telling part first. */
    public String text() {
        return Stream.of(name, summary, description)
                .flatMap(part -> Optional.ofNullable(part).stream())
                .collect(Collectors.joining("\n"));
    }

    private static String required(String value, String field) {
        String text = optional(value);
        if (text == null) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return text;
    }

    /** Cuts instead of refusing: half a description is still worth a diagnosis. */
    private static String optional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        // PostgreSQL text cannot hold a NUL character.
        String text = value.replace("\0", "").strip();
        if (text.length() <= MAX_TEXT_LENGTH) {
            return text;
        }
        // Never between the two halves of one character, such as an emoji.
        int end = Character.isHighSurrogate(text.charAt(MAX_TEXT_LENGTH - 1)) ? MAX_TEXT_LENGTH - 1 : MAX_TEXT_LENGTH;
        return text.substring(0, end);
    }
}
