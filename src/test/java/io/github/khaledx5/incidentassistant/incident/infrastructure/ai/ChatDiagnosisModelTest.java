package io.github.khaledx5.incidentassistant.incident.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import io.github.khaledx5.incidentassistant.FakeChatModel;
import io.github.khaledx5.incidentassistant.incident.Alerts;
import io.github.khaledx5.incidentassistant.incident.application.UnusableAnswerException;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Claim;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.ModelAnswer;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.client.ChatClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ChatDiagnosisModelTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Alert ALERT = Alerts.firing("f1");
    private static final List<Evidence> EVIDENCE = List.of(
            new Evidence("kafka-lag", "Kafka lag", "Symptoms", "Lag grows.", false, false, 0.8),
            new Evidence("kafka-lag", "Kafka lag", "Fix", "Set {max.poll.records} to \"100\".", false, false, 0.7));

    private final FakeChatModel chat = new FakeChatModel();
    private final ChatDiagnosisModel model = new ChatDiagnosisModel(ChatClient.builder(chat), JSON);

    @Test
    void readsAnExplanation() {
        modelAnswers("""
                {"enoughEvidence": true,
                 "cause": {"text": "Too few consumers.", "sources": [1]},
                 "nextSteps": [{"text": "Add consumers.", "sources": [2, 1]}]}
                """);

        assertThat(model.explain(ALERT, EVIDENCE))
                .isEqualTo(new ModelAnswer.Explanation(
                        new Claim("Too few consumers.", List.of(1)),
                        List.of(new Claim("Add consumers.", List.of(2, 1)))));
    }

    @Test
    void readsThatTheEvidenceIsNotEnough() {
        modelAnswers("{\"enoughEvidence\": false, \"cause\": null, \"nextSteps\": []}");

        assertThat(model.explain(ALERT, EVIDENCE)).isEqualTo(new ModelAnswer.NotEnoughEvidence());
    }

    @Test
    void sendsTheAlertAndTheNumberedSourcesAsJson() {
        modelAnswers("{\"enoughEvidence\": false}");

        model.explain(ALERT, EVIDENCE);

        JsonNode question = question();
        assertThat(question.at("/alert/name").asString()).isEqualTo("LagHigh");
        assertThat(question.at("/alert/description").asString()).isEqualTo("Lag is 50000");
        assertThat(question.at("/sources/0/number").asInt()).isEqualTo(1);
        assertThat(question.at("/sources/1/number").asInt()).isEqualTo(2);
        assertThat(question.at("/sources/1/text").asString()).isEqualTo("Set {max.poll.records} to \"100\".");
    }

    @Test
    void marksOnlyThePassagesOfAnAmendment() {
        modelAnswers("{\"enoughEvidence\": false}");

        model.explain(
                ALERT,
                List.of(EVIDENCE.getFirst(), new Evidence("kafka-lag-2", "Change", "Fix", "Wait.", true, false, 0.6)));

        assertThat(question().at("/sources/0").has("amendment")).isFalse();
        assertThat(question().at("/sources/1/amendment").asBoolean()).isTrue();
    }

    /** In the answer evaluation the model refused less when it read about amendments that were not there. */
    @Test
    void explainsAmendmentsOnlyWhenThereIsOne() {
        modelAnswers("{\"enoughEvidence\": false}");

        model.explain(ALERT, EVIDENCE);
        String withoutAmendment = instructions();
        model.explain(ALERT, List.of(new Evidence("kafka-lag-2", "Change", "Fix", "Wait.", true, false, 0.6)));

        assertThat(withoutAmendment).doesNotContain("amendment");
        assertThat(instructions()).startsWith(withoutAmendment).contains("\"amendment\": true");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "I think there are too few consumers.",
                "",
                "{}",
                "{\"enoughEvidence\": true}",
                "{\"enoughEvidence\": true, \"cause\": {\"text\": \"\", \"sources\": [1]}, \"nextSteps\": []}",
                "{\"enoughEvidence\": true, \"cause\": {\"text\": \"a\", \"sources\": [1]}, \"nextSteps\": []}",
                "{\"enoughEvidence\": true, \"cause\": {\"text\": \"a\", \"sources\": [1]}, \"nextSteps\": [null]}",
                "{\"enoughEvidence\": true, \"cause\": {\"text\": \"a\", \"sources\": [null]}, \"nextSteps\": []}",
                "{\"enoughEvidence\": true, \"cause\": {\"text\": \"a\", \"sources\": [1]}, \"nextSte"
            })
    void refusesAnythingElse(String answer) {
        modelAnswers(answer);

        assertThatExceptionOfType(UnusableAnswerException.class).isThrownBy(() -> model.explain(ALERT, EVIDENCE));
    }

    /** The HTTP client reports a wrong address this way. */
    @Test
    void doesNotBlameTheModelForAMistakeInTheConfiguration() {
        chat.answerForAlert("LagHigh", () -> {
            throw new IllegalArgumentException("URI with undefined scheme");
        });

        assertThatIllegalArgumentException().isThrownBy(() -> model.explain(ALERT, EVIDENCE));
    }

    @Test
    void passesOnThatTheModelCannotBeReached() {
        chat.answerForAlert("LagHigh", () -> {
            throw new IllegalStateException("connection refused");
        });

        assertThatIllegalStateException().isThrownBy(() -> model.explain(ALERT, EVIDENCE));
    }

    private void modelAnswers(String answer) {
        chat.answerForAlert("LagHigh", () -> answer);
    }

    private String instructions() {
        return chat.promptForAlert("LagHigh").getSystemMessage().getText();
    }

    /** The fake model has no schema option, so the client adds the format as text after the question. */
    private JsonNode question() {
        String prompt = chat.promptForAlert("LagHigh").getUserMessage().getText();
        return JSON.readTree(prompt.lines().findFirst().orElseThrow());
    }
}
