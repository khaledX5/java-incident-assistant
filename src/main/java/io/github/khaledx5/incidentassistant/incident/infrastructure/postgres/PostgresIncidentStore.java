package io.github.khaledx5.incidentassistant.incident.infrastructure.postgres;

import io.github.khaledx5.incidentassistant.incident.application.IncidentStore;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** {@link IncidentStore} in PostgreSQL. A unique constraint decides what a repeat is, not a prior read. */
@Repository
class PostgresIncidentStore implements IncidentStore {

    private static final String INSERT = """
            INSERT INTO incident (fingerprint, starts_at, name, service, severity, summary, description, status)
            VALUES (:fingerprint, :startsAt, :name, :service, :severity, :summary, :description, :status)
            ON CONFLICT (fingerprint, starts_at) DO NOTHING
            """;

    private static final String BY_ALERT =
            "SELECT * FROM incident WHERE fingerprint = :fingerprint AND starts_at = :startsAt";

    private final JdbcClient jdbc;

    PostgresIncidentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public Incident open(Alert alert) {
        jdbc.sql(INSERT)
                .param("fingerprint", alert.fingerprint())
                .param("startsAt", timestamp(alert.startsAt()))
                .param("name", alert.name())
                .param("service", alert.service())
                .param("severity", alert.severity())
                .param("summary", alert.summary())
                .param("description", alert.description())
                .param("status", IncidentStatus.PENDING.name())
                .update();
        return jdbc.sql(BY_ALERT)
                .param("fingerprint", alert.fingerprint())
                .param("startsAt", timestamp(alert.startsAt()))
                .query(PostgresIncidentStore::incident)
                .single();
    }

    @Override
    public void conclude(UUID incidentId, IncidentStatus result) {
        jdbc.sql("UPDATE incident SET status = :status WHERE id = :id")
                .param("status", result.name())
                .param("id", incidentId)
                .update();
    }

    private static Incident incident(ResultSet row, int rowNumber) throws SQLException {
        Alert alert = new Alert(
                row.getString("fingerprint"),
                row.getString("name"),
                row.getString("service"),
                row.getString("severity"),
                row.getString("summary"),
                row.getString("description"),
                instant(row, "starts_at"));
        return new Incident(
                row.getObject("id", UUID.class),
                alert,
                IncidentStatus.valueOf(row.getString("status")),
                instant(row, "received_at"));
    }

    /** The driver does not accept an {@link Instant}. */
    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }
}
