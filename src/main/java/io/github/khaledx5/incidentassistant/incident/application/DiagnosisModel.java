package io.github.khaledx5.incidentassistant.incident.application;

import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.ModelAnswer;
import java.util.List;

/**
 * A language model that explains an alert. Its answer is a proposal: nothing guarantees that it is right
 * or that it kept to the evidence.
 */
public interface DiagnosisModel {

    /**
     * Any exception other than the one below means that the model could not be asked, so asking again
     * later may work.
     *
     * @throws UnusableAnswerException when the model answered with something else than an explanation
     */
    ModelAnswer explain(Alert alert, List<Evidence> evidence);
}
