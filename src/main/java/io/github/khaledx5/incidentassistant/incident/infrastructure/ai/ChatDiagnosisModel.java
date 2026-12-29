package io.github.khaledx5.incidentassistant.incident.infrastructure.ai;

import io.github.khaledx5.incidentassistant.incident.application.DiagnosisModel;
import io.github.khaledx5.incidentassistant.incident.application.UnusableAnswerException;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.ModelAnswer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link DiagnosisModel} on any chat model Spring AI supports.
 *
 * <p>Alerts and documents are written by many people, so their text goes into the prompt as JSON: quotes
 * and line breaks are escaped, and no document can pretend to end the data and start giving orders. That
 * lowers the risk but cannot remove it, which is why the model gets no tools and its answer is checked.
 */
@Component
class ChatDiagnosisModel implements DiagnosisModel {

    private final ChatClient chat;
    private final JsonMapper json;
    private final SystemMessage instructions;
    private final SystemMessage instructionsWithAmendments;

    ChatDiagnosisModel(ChatClient.Builder chat, JsonMapper json) {
        this.chat = chat.build();
        this.json = json;
        String always = read("prompts/diagnosis.txt");
        this.instructions = new SystemMessage(always);
        this.instructionsWithAmendments = new SystemMessage(always + read("prompts/amendments.txt"));
    }

    @Override
    public ModelAnswer explain(Alert alert, List<Evidence> evidence) {
        UserMessage question = new UserMessage(json.writeValueAsString(DiagnosisQuestion.of(alert, evidence)));
        DiagnosisReply reply = ask(instructionsFor(evidence), question);
        if (reply == null) {
            throw new UnusableAnswerException("The model returned nothing", null);
        }
        try {
            return reply.toAnswer();
        } catch (IllegalArgumentException ex) {
            throw new UnusableAnswerException("The model returned an incomplete explanation", ex);
        }
    }

    /**
     * Amendments are explained only when there is one. In the answer evaluation the model explained an alert
     * that it had refused before, once it read about amendments that were not there.
     */
    private SystemMessage instructionsFor(List<Evidence> evidence) {
        return evidence.stream().anyMatch(Evidence::amendment) ? instructionsWithAmendments : instructions;
    }

    /**
     * Only unreadable JSON is the model's fault. Everything else, such as a wrong address in the
     * configuration, has to stay a failure, or it would be stored as the final result of the incident.
     */
    private DiagnosisReply ask(SystemMessage rules, UserMessage question) {
        try {
            // Ready-made messages, because the client would treat plain text as a template with {variables}.
            return chat.prompt()
                    .messages(rules, question)
                    .call()
                    .entity(DiagnosisReply.class, options -> options.useProviderStructuredOutput());
        } catch (JacksonException ex) {
            throw new UnusableAnswerException("The model returned something else than the expected JSON", ex);
        }
    }

    private static String read(String file) {
        try {
            return new ClassPathResource(file).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
