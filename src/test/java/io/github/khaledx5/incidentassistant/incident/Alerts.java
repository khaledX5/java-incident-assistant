package io.github.khaledx5.incidentassistant.incident;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import java.time.Instant;

/** Alerts for tests. */
public final class Alerts {

    public static final Instant NOON = Instant.parse("2026-12-24T12:00:00Z");

    private Alerts() {}

    public static Alert firing(String fingerprint) {
        return firing(fingerprint, NOON);
    }

    public static Alert firing(String fingerprint, Instant startsAt) {
        return new Alert(fingerprint, "LagHigh", "orders", "critical", "Orders are late", "Lag is 50000", startsAt);
    }
}
