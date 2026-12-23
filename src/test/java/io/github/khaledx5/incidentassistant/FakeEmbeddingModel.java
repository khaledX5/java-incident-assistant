package io.github.khaledx5.incidentassistant;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/** Gives the same text the same vector every time, and fails for chosen texts on request. */
public final class FakeEmbeddingModel implements EmbeddingModel {

    private static final int DIMENSIONS = 384;

    private final Map<String, AtomicInteger> failuresLeft = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> calls = new ConcurrentHashMap<>();
    private final Set<String> topics = ConcurrentHashMap.newKeySet();

    /** The next {@code times} calls with a text that contains {@code fragment} throw an exception. */
    public void failFor(String fragment, int times) {
        calls.put(fragment, new AtomicInteger());
        failuresLeft.put(fragment, new AtomicInteger(times));
    }

    /** From now on all texts that contain {@code topic} mean the same. */
    public void treatAsAlike(String topic) {
        topics.add(topic);
    }

    /** Calls since {@link #failFor} with a text that contains {@code fragment}. */
    public int callsFor(String fragment) {
        return calls.get(fragment).get();
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> texts = request.getInstructions();
        texts.forEach(this::failIfRequested);
        return new EmbeddingResponse(IntStream.range(0, texts.size())
                .mapToObj(index -> new Embedding(vectorOf(texts.get(index)), index))
                .toList());
    }

    @Override
    public float[] embed(Document document) {
        return vectorOf(document.getText());
    }

    private void failIfRequested(String text) {
        failuresLeft.forEach((fragment, left) -> {
            if (!text.contains(fragment)) {
                return;
            }
            calls.get(fragment).incrementAndGet();
            if (left.getAndUpdate(count -> Math.max(0, count - 1)) > 0) {
                throw new IllegalStateException("Requested failure for " + fragment);
            }
        });
    }

    private float[] vectorOf(String text) {
        String meaning = topics.stream().filter(text::contains).findFirst().orElse(text);
        float[] vector = new float[DIMENSIONS];
        vector[Math.floorMod(meaning.hashCode(), DIMENSIONS)] = 1;
        return vector;
    }
}
