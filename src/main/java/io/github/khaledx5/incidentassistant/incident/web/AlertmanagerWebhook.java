package io.github.khaledx5.incidentassistant.incident.web;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * The parts of an Alertmanager webhook notification this service needs. One notification is a group of
 * alerts, and may mix firing and resolved ones.
 *
 * <p>Alertmanager does not repeat a refused notification, so its {@code max_alerts} must not exceed the
 * limit here.
 */
record AlertmanagerWebhook(@NotNull @Size(max = 1_000) List<@NotNull @Valid GroupedAlert> alerts) {

    List<Alert> firingAlerts() {
        return alerts.stream()
                .filter(GroupedAlert::isFiring)
                .map(GroupedAlert::toAlert)
                .toList();
    }

    record GroupedAlert(
            @NotBlank String status,
            @NotNull Map<String, String> labels,
            Map<String, String> annotations,
            @NotNull Instant startsAt,
            @NotBlank @Size(max = 100) String fingerprint) {

        /** Prometheus gives every alert this label, but other senders may not. */
        private static final String UNNAMED = "unnamed alert";

        GroupedAlert {
            annotations = annotations == null ? Map.of() : annotations;
        }

        boolean isFiring() {
            return "firing".equals(status);
        }

        Alert toAlert() {
            return new Alert(
                    fingerprint,
                    name(),
                    labels.get("service"),
                    labels.get("severity"),
                    annotations.get("summary"),
                    annotations.get("description"),
                    startsAt);
        }

        private String name() {
            String name = labels.get("alertname");
            return name == null || name.isBlank() ? UNNAMED : name;
        }
    }
}
