package io.github.khaledx5.incidentassistant;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * Gives prepared answers, chosen by the name of the alert in the prompt. Not by any other text, because the
 * tests share one database and a prompt can contain the runbook of another test.
 */
public final class FakeChatModel implements ChatModel {

    private final Map<String, Supplier<String>> answers = new ConcurrentHashMap<>();
    private final Map<String, Prompt> prompts = new ConcurrentHashMap<>();

    /** Answers every prompt about this alert. The supplier may throw instead. */
    public void answerForAlert(String name, Supplier<String> answer) {
        answers.put(name, answer);
    }

    /** The last prompt about this alert. */
    public Prompt promptForAlert(String name) {
        return prompts.get(name);
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        String alert = answers.keySet().stream()
                .filter(name -> prompt.getContents().contains("\"name\":\"" + name + "\""))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No answer prepared for: " + prompt.getContents()));
        prompts.put(alert, prompt);
        String answer = answers.get(alert).get();
        return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
    }
}
