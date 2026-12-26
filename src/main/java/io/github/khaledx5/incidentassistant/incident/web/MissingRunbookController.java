package io.github.khaledx5.incidentassistant.incident.web;

import io.github.khaledx5.incidentassistant.incident.application.IncidentStore;
import io.github.khaledx5.incidentassistant.incident.domain.MissingRunbook;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Shows which runbooks the team lacks. */
@RestController
@RequestMapping("/api/v1/missing-runbooks")
class MissingRunbookController {

    private final IncidentStore incidents;

    MissingRunbookController(IncidentStore incidents) {
        this.incidents = incidents;
    }

    /** The alerts that no document explains, the most repeated first. */
    @GetMapping
    List<MissingRunbook> mostRepeated(@RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return incidents.missingRunbooks(limit);
    }
}
