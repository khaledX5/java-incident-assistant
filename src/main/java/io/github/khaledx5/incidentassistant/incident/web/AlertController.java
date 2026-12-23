package io.github.khaledx5.incidentassistant.incident.web;

import io.github.khaledx5.incidentassistant.incident.application.AlertPublisher;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Receives alerts. Point a {@code webhook_configs} receiver of Alertmanager at it. */
@RestController
@RequestMapping("/api/v1/alerts")
class AlertController {

    private final AlertPublisher alerts;

    AlertController(AlertPublisher alerts) {
        this.alerts = alerts;
    }

    /**
     * Queues the firing alerts of a notification. When one of them cannot be queued the whole request
     * fails and Alertmanager sends it again; the ones already queued are then recognised as repeats.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    void receive(@Valid @RequestBody AlertmanagerWebhook notification) {
        notification.firingAlerts().forEach(alerts::publish);
    }
}
