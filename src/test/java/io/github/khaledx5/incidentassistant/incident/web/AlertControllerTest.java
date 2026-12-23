package io.github.khaledx5.incidentassistant.incident.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import io.github.khaledx5.incidentassistant.incident.application.AlertNotQueuedException;
import io.github.khaledx5.incidentassistant.incident.application.AlertPublisher;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(AlertController.class)
class AlertControllerTest {

    /** What Alertmanager sends, including the fields this service does not read. */
    private static final String NOTIFICATION = """
            {
              "version": "4",
              "groupKey": "{}:{alertname=\\"KafkaConsumerLagHigh\\"}",
              "truncatedAlerts": 0,
              "status": "firing",
              "receiver": "incident-assistant",
              "groupLabels": {"alertname": "KafkaConsumerLagHigh"},
              "commonLabels": {"alertname": "KafkaConsumerLagHigh"},
              "commonAnnotations": {},
              "externalURL": "http://alertmanager:9093",
              "alerts": [
                {
                  "status": "firing",
                  "labels": {"alertname": "KafkaConsumerLagHigh", "service": "orders", "severity": "critical"},
                  "annotations": {"summary": "Orders are late", "description": "Lag is 50000"},
                  "startsAt": "2026-12-24T12:00:00.123Z",
                  "endsAt": "0001-01-01T00:00:00Z",
                  "generatorURL": "http://prometheus:9090/graph",
                  "fingerprint": "c4ca4238a0b92382"
                },
                {
                  "status": "resolved",
                  "labels": {"alertname": "KafkaConsumerLagHigh", "service": "payments"},
                  "annotations": {},
                  "startsAt": "2026-12-24T11:00:00Z",
                  "endsAt": "2026-12-24T11:30:00Z",
                  "generatorURL": "http://prometheus:9090/graph",
                  "fingerprint": "c81e728d9d4c2f63"
                }
              ]
            }
            """;

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AlertPublisher alerts;

    @Test
    void queuesTheFiringAlertsOfANotification() {
        assertThat(post(NOTIFICATION)).hasStatus(HttpStatus.ACCEPTED);

        verify(alerts)
                .publish(new Alert(
                        "c4ca4238a0b92382",
                        "KafkaConsumerLagHigh",
                        "orders",
                        "critical",
                        "Orders are late",
                        "Lag is 50000",
                        Instant.parse("2026-12-24T12:00:00.123Z")));
        verifyNoMoreInteractions(alerts);
    }

    @Test
    void acceptsAnAlertWithOnlyTheFieldsItNeeds() {
        assertThat(post("""
                {"alerts": [{"status": "firing", "labels": {"alertname": null}, "startsAt": "2026-12-24T12:00:00Z", "fingerprint": "f1"}]}
                """)).hasStatus(HttpStatus.ACCEPTED);

        verify(alerts)
                .publish(new Alert(
                        "f1", "unnamed alert", null, null, null, null, Instant.parse("2026-12-24T12:00:00Z")));
    }

    @Test
    void listsWhatIsMissing() {
        assertThat(post("{\"alerts\": [{}]}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.errors[*].field")
                .asArray()
                .containsExactly("alerts[0].fingerprint", "alerts[0].labels", "alerts[0].startsAt", "alerts[0].status");
        assertThat(post("{}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("{\"alerts\": [null]}")).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(alerts);
    }

    /** Alertmanager gives up on a 4xx answer and tries again after a 5xx one. */
    @Test
    void asksAlertmanagerToRetryWhenTheQueueIsDown() {
        willThrow(new AlertNotQueuedException("f1", new IllegalStateException("broker-1 is down")))
                .given(alerts)
                .publish(any());

        MvcTestResult result = post(NOTIFICATION);

        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(result).bodyText().contains("Send them again").doesNotContain("broker-1");
    }

    private MvcTestResult post(String body) {
        return mvc.post()
                .uri("/api/v1/alerts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
