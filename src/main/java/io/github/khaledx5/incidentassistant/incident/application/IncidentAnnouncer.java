package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;

/** Tells other systems, such as a chat bot, how the diagnosis of an incident ended. */
public interface IncidentAnnouncer {

    /** Returns once the announcement is safely sent. In rare cases one incident is announced twice. */
    void announce(Incident incident, Conclusion conclusion);
}
