package io.github.khaledx5.incidentassistant.incident.web;

import io.github.khaledx5.incidentassistant.incident.application.IncidentStore;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Shows incidents and what was found out about them. */
@RestController
@RequestMapping("/api/v1/incidents")
class IncidentController {

    private final IncidentStore incidents;

    IncidentController(IncidentStore incidents) {
        this.incidents = incidents;
    }

    /** The latest incidents, the newest first. */
    @GetMapping
    List<IncidentResponse> latest(@RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return incidents.latest(limit).stream().map(IncidentResponse::of).toList();
    }

    @GetMapping("/{id}")
    IncidentResponse byId(@PathVariable UUID id) {
        return incidents
                .find(id)
                .map(IncidentResponse::of)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no incident " + id));
    }
}
