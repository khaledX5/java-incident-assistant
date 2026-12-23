package io.github.khaledx5.incidentassistant.incident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.khaledx5.incidentassistant.IntegrationTest;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The path of an alert from the webhook through Kafka to a stored incident. */
@IntegrationTest
class AlertIntakeIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void storesARepeatedAlertOnce() {
        fire("intake-repeated", "2026-12-24T12:00:00Z");
        fire("intake-repeated", "2026-12-24T12:00:00Z");
        fire("intake-repeated", "2026-12-24T15:00:00Z");

        // Alerts with one fingerprint are handled in order, so the repeat is done once the last one is.
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(startsOf("intake-repeated")).contains("15:00"));
        assertThat(startsOf("intake-repeated")).containsExactly("12:00", "15:00");
    }

    private void fire(String fingerprint, String startsAt) {
        String body = """
                {"alerts": [{
                  "status": "firing",
                  "labels": {"alertname": "LagHigh", "service": "orders"},
                  "startsAt": "%s",
                  "fingerprint": "%s"
                }]}
                """.formatted(startsAt, fingerprint);
        assertThat(mvc.post()
                        .uri("/api/v1/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .hasStatus(HttpStatus.ACCEPTED);
    }

    private List<String> startsOf(String fingerprint) {
        return jdbc.sql("""
                        SELECT to_char(starts_at AT TIME ZONE 'UTC', 'HH24:MI')
                        FROM incident WHERE fingerprint = ? ORDER BY starts_at
                        """).param(fingerprint).query(String.class).list();
    }
}
