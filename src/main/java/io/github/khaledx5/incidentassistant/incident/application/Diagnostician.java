package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.EvidenceGate;
import io.github.khaledx5.incidentassistant.incident.domain.InvalidCitationException;
import io.github.khaledx5.incidentassistant.incident.domain.ModelAnswer;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Explains an alert from what the team wrote down, or says that it cannot. */
@Service
class Diagnostician {

    private static final Logger log = LoggerFactory.getLogger(Diagnostician.class);

    private final EvidenceSearch evidenceSearch;
    private final EvidenceGate gate;
    private final DiagnosisModel model;

    Diagnostician(EvidenceSearch evidenceSearch, EvidenceGate gate, DiagnosisModel model) {
        this.evidenceSearch = evidenceSearch;
        this.gate = gate;
        this.model = model;
    }

    /** Fails only when there was no answer at all, so that trying again makes sense. */
    Conclusion diagnose(Alert alert) {
        List<Evidence> evidence = evidenceSearch.findFor(alert);
        if (!gate.isEnough(evidence)) {
            return Conclusion.notEnoughEvidence();
        }
        try {
            return conclude(model.explain(alert, evidence), evidence);
        } catch (UnusableAnswerException | InvalidCitationException ex) {
            log.warn("Rejected the answer of the model for alert {}", alert.fingerprint(), ex);
            return Conclusion.answerRejected();
        }
    }

    private static Conclusion conclude(ModelAnswer answer, List<Evidence> evidence) {
        return switch (answer) {
            case ModelAnswer.NotEnoughEvidence() -> Conclusion.notEnoughEvidence();
            case ModelAnswer.Explanation explanation -> Conclusion.diagnosed(Diagnosis.of(explanation, evidence));
        };
    }
}
