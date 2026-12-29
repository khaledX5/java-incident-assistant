package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.EvidenceGate;
import io.github.khaledx5.incidentassistant.incident.domain.InvalidCitationException;
import io.github.khaledx5.incidentassistant.incident.domain.ModelAnswer;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Explains an alert from what the team wrote down, or says that it cannot. */
@Service
public class Diagnostician {

    private static final Logger log = LoggerFactory.getLogger(Diagnostician.class);

    private static final String OBSERVATION = "incident.diagnosis";
    private static final String OUTCOME = "outcome";

    private final EvidenceSearch evidenceSearch;
    private final EvidenceGate gate;
    private final DiagnosisModel model;
    private final ObservationRegistry observations;

    Diagnostician(
            EvidenceSearch evidenceSearch, EvidenceGate gate, DiagnosisModel model, ObservationRegistry observations) {
        this.evidenceSearch = evidenceSearch;
        this.gate = gate;
        this.model = model;
        this.observations = observations;
    }

    /** Fails only when there was no answer at all, so that trying again makes sense. */
    public Conclusion diagnose(Alert alert) {
        Observation observation = Observation.createNotStarted(OBSERVATION, observations);
        return observation.observe(() -> {
            try {
                return diagnose(alert, observation);
            } catch (RuntimeException | Error ex) {
                // Not set up front: a running diagnosis would be counted as a failed one.
                record(DiagnosisOutcome.FAILED, observation);
                throw ex;
            }
        });
    }

    private Conclusion diagnose(Alert alert, Observation observation) {
        List<Evidence> evidence = evidenceSearch.findFor(alert);
        if (!gate.isEnough(evidence)) {
            record(DiagnosisOutcome.REFUSED_BY_GATE, observation);
            return Conclusion.notEnoughEvidence();
        }
        // Before the model is asked, so that a failure here does not cost its answer.
        Optional<Evidence> alsoCheck = evidenceSearch
                .findElsewhere(alert, evidence.getFirst().documentId())
                .filter(other -> gate.isCloseSecond(other, evidence));
        try {
            Conclusion conclusion = conclude(model.explain(alert, evidence), evidence);
            conclusion = alsoCheck.map(conclusion::withAlsoCheck).orElse(conclusion);
            record(
                    conclusion.diagnosis() == null ? DiagnosisOutcome.REFUSED_BY_MODEL : DiagnosisOutcome.DIAGNOSED,
                    observation);
            return conclusion;
        } catch (UnusableAnswerException | InvalidCitationException ex) {
            log.warn("Rejected the answer of the model for alert {}", alert.fingerprint(), ex);
            record(DiagnosisOutcome.ANSWER_REJECTED, observation);
            return Conclusion.answerRejected();
        }
    }

    private static Conclusion conclude(ModelAnswer answer, List<Evidence> evidence) {
        return switch (answer) {
            case ModelAnswer.NotEnoughEvidence() -> Conclusion.notEnoughEvidence();
            case ModelAnswer.Explanation explanation -> Conclusion.diagnosed(Diagnosis.of(explanation, evidence));
        };
    }

    private static void record(DiagnosisOutcome outcome, Observation observation) {
        observation.lowCardinalityKeyValue(OUTCOME, outcome.tag());
    }
}
