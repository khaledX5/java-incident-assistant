package io.github.khaledx5.incidentassistant.incident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.khaledx5.incidentassistant.FakeChatConfiguration;
import io.github.khaledx5.incidentassistant.FakeEmbeddingConfiguration;
import io.github.khaledx5.incidentassistant.KafkaTestConfiguration;
import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** One trace has to cover the webhook, Kafka and the diagnosis. Over real HTTP, because MockMvc has no spans. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.ai.model.embedding=none",
            "spring.ai.model.chat=none",
            "management.opentelemetry.tracing.export.schedule-delay=100ms"
        })
@AutoConfigureTracing
@Import({
    KafkaTestConfiguration.class,
    PostgresTestConfiguration.class,
    FakeEmbeddingConfiguration.class,
    FakeChatConfiguration.class,
    AlertTraceIT.SpanConfiguration.class
})
class AlertTraceIT {

    private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
    private static final String CALLER_SPAN_ID = "00f067aa0ba902b7";

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private InMemorySpanExporter spans;

    @Test
    void followsAnAlertFromTheWebhookToTheAnnouncement() throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<Void> health =
                    client.send(request("/actuator/health").GET().build(), HttpResponse.BodyHandlers.discarding());
            assertThat(health.statusCode()).isEqualTo(200);
            HttpResponse<Void> response = client.send(
                    request("/api/v1/alerts")
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("""
                                    {"alerts": [{"status": "firing", "labels": {"alertname": "FountainDry"},
                                     "startsAt": "2026-12-24T12:00:00Z", "fingerprint": "trace-1"}]}
                                    """))
                            .build(),
                    HttpResponse.BodyHandlers.discarding());
            assertThat(response.statusCode()).isEqualTo(202);
        }

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(namesOfTheTrace())
                        .containsExactlyInAnyOrder(
                                "http post /api/v1/alerts",
                                "alerts.fired send",
                                "alerts.fired process",
                                "incident.diagnosis",
                                "incidents.diagnosed send"));
    }

    /** Both requests claim to belong to the same trace, so a span of the health check would show up in it. */
    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("traceparent", "00-" + TRACE_ID + "-" + CALLER_SPAN_ID + "-01");
    }

    private List<String> namesOfTheTrace() {
        return spans.getFinishedSpanItems().stream()
                .filter(span -> span.getTraceId().equals(TRACE_ID))
                .map(SpanData::getName)
                .toList();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SpanConfiguration {

        @Bean
        InMemorySpanExporter spanExporter() {
            return InMemorySpanExporter.create();
        }
    }
}
