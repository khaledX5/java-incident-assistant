package io.github.khaledx5.incidentassistant.incident.infrastructure.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.incident.Alerts;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, PostgresIncidentStore.class})
class PostgresIncidentStoreIT {

    @Autowired
    private PostgresIncidentStore store;

    @Test
    void opensAnIncidentForANewAlert() {
        Alert alert = Alerts.firing("f1");

        Incident incident = store.open(alert);

        assertThat(incident.id()).isNotNull();
        assertThat(incident.alert()).isEqualTo(alert);
        assertThat(incident.status()).isEqualTo(IncidentStatus.PENDING);
        assertThat(incident.receivedAt()).isNotNull();
    }

    @Test
    void keepsAnAlertWithoutOptionalFields() {
        Alert alert = new Alert("f1", "LagHigh", null, null, null, null, Alerts.NOON);

        assertThat(store.open(alert).alert()).isEqualTo(alert);
    }

    @Test
    void returnsTheSameIncidentForARepeatedAlert() {
        Incident first = store.open(Alerts.firing("f1"));

        assertThat(store.open(Alerts.firing("f1"))).isEqualTo(first);
    }

    @Test
    void remembersTheResultWhenTheAlertIsRepeated() {
        Incident incident = store.open(Alerts.firing("f1"));

        store.conclude(incident.id(), IncidentStatus.NOT_ENOUGH_EVIDENCE);

        assertThat(store.open(Alerts.firing("f1")).status()).isEqualTo(IncidentStatus.NOT_ENOUGH_EVIDENCE);
    }

    @Test
    void opensANewIncidentWhenTheProblemComesBack() {
        Incident first = store.open(Alerts.firing("f1"));

        Incident second = store.open(Alerts.firing("f1", Alerts.NOON.plusSeconds(3600)));

        assertThat(second.id()).isNotEqualTo(first.id());
    }

    @Test
    void tellsTwoAlertsThatStartedTogetherApart() {
        assertThat(store.open(Alerts.firing("f1")).id())
                .isNotEqualTo(store.open(Alerts.firing("f2")).id());
    }
}
