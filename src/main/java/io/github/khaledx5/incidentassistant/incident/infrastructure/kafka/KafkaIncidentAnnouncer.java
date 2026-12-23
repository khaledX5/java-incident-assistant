package io.github.khaledx5.incidentassistant.incident.infrastructure.kafka;

import io.github.khaledx5.incidentassistant.incident.application.IncidentAnnouncer;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.messaging.ConfirmedSender;
import org.springframework.stereotype.Component;

/** Kafka adapter for {@link IncidentAnnouncer}. */
@Component
class KafkaIncidentAnnouncer implements IncidentAnnouncer {

    private final ConfirmedSender sender;

    KafkaIncidentAnnouncer(ConfirmedSender sender) {
        this.sender = sender;
    }

    @Override
    public void announce(Incident incident, Conclusion conclusion) {
        sender.send(IncidentTopics.DIAGNOSED, incident.id().toString(), IncidentDiagnosed.of(incident, conclusion));
    }
}
