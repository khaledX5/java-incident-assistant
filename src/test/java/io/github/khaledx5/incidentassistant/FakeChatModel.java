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

/** Gives prepared answers, chosen by a text that only the prompt of one test contains. */
public final class FakeChatModel implements ChatModel {

    private final Map<String, Supplier<String>> answers = new ConcurrentHashMap<>();
    private final Map<String, Prompt> prompts = new ConcurrentHashMap<>();

    /** Answers every prompt that contains {@code fragment}. The supplier may throw instead. */
    public void answerFor(String fragment, Supplier<String> answer) {
        answers.put(fragment, answer);
    }

    /** The last prompt that contained {@code fragment}. */
    public Prompt promptFor(String fragment) {
        return prompts.get(fragment);
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        String fragment = answers.keySet().stream()
                .filter(prompt.getContents()::contains)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No answer prepared for: " + prompt.getContents()));
        prompts.put(fragment, prompt);
        String answer = answers.get(fragment).get();
        return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
    }
}
