package io.github.khaledx5.incidentassistant.incident.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings for diagnosing incidents. */
@ConfigurationProperties("incident")
public record IncidentProperties(@DefaultValue EvidenceSettings evidence) {

    /**
     * @param passages most passages to base a diagnosis on
     * @param minSimilarity how similar the closest passage has to be to the alert. Depends on the
     *     embedding model, so measure it again after changing that.
     */
    public record EvidenceSettings(
            @DefaultValue("5") int passages,
            @DefaultValue("0.45") double minSimilarity) {}
}
