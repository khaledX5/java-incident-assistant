package io.github.khaledx5.incidentassistant.incident.infrastructure.knowledge;

import io.github.khaledx5.incidentassistant.incident.application.EvidenceSearch;
import io.github.khaledx5.incidentassistant.incident.application.IncidentProperties;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.knowledge.application.KnowledgeSearch;
import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.SearchQuery;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** {@link EvidenceSearch} in the knowledge module. */
@Component
class KnowledgeEvidenceSearch implements EvidenceSearch {

    /** An alert about one service is often caused by another one, such as its database. */
    private static final Optional<String> ANY_SERVICE = Optional.empty();

    private final KnowledgeSearch knowledge;
    private final int passages;

    KnowledgeEvidenceSearch(KnowledgeSearch knowledge, IncidentProperties properties) {
        this.knowledge = knowledge;
        this.passages = properties.evidence().passages();
    }

    @Override
    public List<Evidence> findFor(Alert alert) {
        return knowledge.searchDocument(new SearchQuery(alert.text(), ANY_SERVICE, passages, alert.startsAt())).stream()
                .map(KnowledgeEvidenceSearch::evidence)
                .toList();
    }

    @Override
    public Optional<Evidence> findElsewhere(Alert alert, String documentId) {
        return knowledge
                .searchElsewhere(alert.text(), documentId, alert.startsAt())
                .map(KnowledgeEvidenceSearch::evidence);
    }

    private static Evidence evidence(FoundChunk chunk) {
        return new Evidence(
                chunk.documentId(),
                chunk.title(),
                chunk.section(),
                chunk.text(),
                chunk.amendment(),
                chunk.contested(),
                chunk.similarity());
    }
}
