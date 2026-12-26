package io.github.khaledx5.incidentassistant.incident.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * An alert that no document of the team explains, however often it fired.
 *
 * @param service null when the alert does not name one
 * @param refusals how many incidents ended without enough evidence since the alert was last diagnosed
 * @param firstSeen when the first of these incidents started
 * @param lastSeen when the last of these incidents started
 * @param latestIncident the one that arrived last
 */
public record MissingRunbook(
        String alertName, String service, long refusals, Instant firstSeen, Instant lastSeen, UUID latestIncident) {}
