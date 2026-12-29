package io.github.khaledx5.incidentassistant.incident.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.sun.net.httpserver.HttpServer;
import io.github.khaledx5.incidentassistant.incident.Alerts;
import io.github.khaledx5.incidentassistant.incident.domain.Evidence;
import io.github.khaledx5.incidentassistant.incident.domain.ModelAnswer;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.model.chat.client.autoconfigure.ChatClientAutoConfiguration;
import org.springframework.ai.model.chat.observation.autoconfigure.ChatObservationAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaApiAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaChatAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.ai.retry.autoconfigure.SpringAiRetryAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration;
import org.springframework.boot.micrometer.observation.autoconfigure.ObservationAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The real client with the settings from application.yaml, against a server that only looks like Ollama. */
@SpringBootTest(
        classes = ChatDiagnosisModel.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.http.clients.read-timeout=500ms")
@ImportAutoConfiguration({
    JacksonAutoConfiguration.class,
    HttpClientAutoConfiguration.class,
    ImperativeHttpClientAutoConfiguration.class,
    RestClientAutoConfiguration.class,
    SpringAiRetryAutoConfiguration.class,
    ToolCallingAutoConfiguration.class,
    OllamaApiAutoConfiguration.class,
    OllamaChatAutoConfiguration.class,
    ChatClientAutoConfiguration.class,
    ObservationAutoConfiguration.class,
    MetricsAutoConfiguration.class,
    CompositeMeterRegistryAutoConfiguration.class,
    SimpleMetricsExportAutoConfiguration.class,
    ChatObservationAutoConfiguration.class
})
class OllamaDiagnosisModelTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<Evidence> EVIDENCE =
            List.of(new Evidence("kafka-lag", "Kafka lag", "Fix", "Add consumers.", false, false, 0.8));

    private static final int INPUT_TOKENS = 900;
    private static final int OUTPUT_TOKENS = 120;

    private static final List<String> requests = new CopyOnWriteArrayList<>();
    private static final CountDownLatch testsAreDone = new CountDownLatch(1);
    private static final ExecutorService threads = Executors.newCachedThreadPool();
    private static final HttpServer ollama = startServer();

    /** Null makes the server read the request and never answer. */
    private static volatile String answer;

    @Autowired
    private ChatDiagnosisModel model;

    @Autowired
    private MeterRegistry meters;

    @DynamicPropertySource
    static void useTheFakeServer(DynamicPropertyRegistry properties) {
        properties.add(
                "spring.ai.ollama.base-url",
                () -> "http://127.0.0.1:" + ollama.getAddress().getPort());
    }

    @BeforeEach
    void forgetEarlierRequests() {
        requests.clear();
        meters.clear();
    }

    @AfterAll
    static void stopServer() {
        testsAreDone.countDown();
        ollama.stop(0);
        threads.shutdownNow();
    }

    @Test
    void asksForTheExpectedJsonWithoutReasoningOrChance() {
        answer = "{\"enoughEvidence\": false, \"cause\": null, \"nextSteps\": []}";

        assertThat(model.explain(Alerts.firing("f1"), EVIDENCE)).isEqualTo(new ModelAnswer.NotEnoughEvidence());

        JsonNode request = JSON.readTree(requests.getFirst());
        assertThat(request.at("/think").asBoolean(true)).isFalse();
        assertThat(request.at("/stream").asBoolean(true)).isFalse();
        assertThat(request.at("/options/temperature").asDouble(1)).isZero();
        assertThat(request.at("/options/num_ctx").asInt()).isEqualTo(8192);
        assertThat(request.at("/format/properties").propertyNames())
                .containsExactlyInAnyOrder("enoughEvidence", "cause", "nextSteps");
        assertThat(request.at("/tools").isEmpty()).isTrue();
        assertThat(request.at("/messages/0/role").asString()).isEqualTo("system");
        assertThat(request.at("/messages/1/role").asString()).isEqualTo("user");
    }

    /** Recorded by Spring AI. The dashboards depend on the names, so an upgrade must not change them unnoticed. */
    @Test
    void countsTokensAndMeasuresHowLongTheModelTook() {
        answer = "{\"enoughEvidence\": false}";

        model.explain(Alerts.firing("f1"), EVIDENCE);

        assertThat(tokens("input")).isEqualTo(INPUT_TOKENS);
        assertThat(tokens("output")).isEqualTo(OUTPUT_TOKENS);
        assertThat(meters.get("gen_ai.client.operation").timer().count()).isEqualTo(1);
    }

    /** Kafka repeats the alert, so a second try in here would only multiply the waiting. */
    @Test
    void givesUpOnASilentModelAfterOneTry() {
        answer = null;

        assertThatExceptionOfType(ResourceAccessException.class)
                .isThrownBy(() -> model.explain(Alerts.firing("f1"), EVIDENCE));

        assertThat(requests).hasSize(1);
    }

    private double tokens(String type) {
        return meters.get("gen_ai.client.token.usage")
                .tag("gen_ai.token.type", type)
                .counter()
                .count();
    }

    private static HttpServer startServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.setExecutor(threads);
            server.createContext("/api/chat", exchange -> {
                requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                if (answer == null) {
                    awaitEndOfTests();
                    return;
                }
                byte[] body = JSON.writeValueAsBytes(JSON.createObjectNode()
                        .put("model", "qwen3:8b")
                        .put("created_at", "2026-12-24T12:00:00Z")
                        .put("done", true)
                        .put("prompt_eval_count", INPUT_TOKENS)
                        .put("eval_count", OUTPUT_TOKENS)
                        .set(
                                "message",
                                JSON.createObjectNode().put("role", "assistant").put("content", answer)));
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException("Could not start the fake server", ex);
        }
    }

    private static void awaitEndOfTests() {
        try {
            testsAreDone.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
