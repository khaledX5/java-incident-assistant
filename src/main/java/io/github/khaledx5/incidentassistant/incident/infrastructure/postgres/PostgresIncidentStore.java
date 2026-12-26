package io.github.khaledx5.incidentassistant.incident.infrastructure.postgres;

import io.github.khaledx5.incidentassistant.incident.application.IncidentStore;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import io.github.khaledx5.incidentassistant.incident.domain.IncidentStatus;
import io.github.khaledx5.incidentassistant.incident.domain.MissingRunbook;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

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

    private static final String CONCLUDE = """
            UPDATE incident SET status = :status, diagnosis = :diagnosis::jsonb
            WHERE id = :id AND status = :pending
            """;

    /**
     * Reads the table once: from the newest incident of an alert back to the oldest, a refusal counts until the
     * first diagnosis is met.
     */
    private static final String MISSING_RUNBOOKS = """
            SELECT name, service, count(*) AS refusals, min(starts_at) AS first_seen, max(starts_at) AS last_seen,
                   (array_agg(id ORDER BY id DESC))[1] AS latest_incident
            FROM (SELECT *, bool_or(status = :diagnosed)
                                OVER (PARTITION BY name, service ORDER BY id DESC) AS explained_since
                  FROM incident) AS history
            WHERE status = :refused AND NOT explained_since
            GROUP BY name, service
            ORDER BY refusals DESC, last_seen DESC, latest_incident DESC
            LIMIT :limit
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;

    PostgresIncidentStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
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
                .query(this::incident)
                .single();
    }

    @Override
    public Incident conclude(UUID incidentId, Conclusion conclusion) {
        jdbc.sql(CONCLUDE)
                .param("pending", IncidentStatus.PENDING.name())
                .param("status", conclusion.status().name())
                .param(
                        "diagnosis",
                        conclusion.diagnosis() == null ? null : json.writeValueAsString(conclusion.diagnosis()))
                .param("id", incidentId)
                .update();
        return find(incidentId).orElseThrow();
    }

    @Override
    public void markAnnounced(UUID incidentId) {
        jdbc.sql("UPDATE incident SET announced_at = now() WHERE id = :id")
                .param("id", incidentId)
                .update();
    }

    @Override
    public Optional<Incident> find(UUID incidentId) {
        return jdbc.sql("SELECT * FROM incident WHERE id = :id")
                .param("id", incidentId)
                .query(this::incident)
                .optional();
    }

    /** The ids are UUIDs of version 7, which grow with time, so the primary key already has this order. */
    @Override
    public List<Incident> latest(int limit) {
        return jdbc.sql("SELECT * FROM incident ORDER BY id DESC LIMIT :limit")
                .param("limit", limit)
                .query(this::incident)
                .list();
    }

    @Override
    public List<MissingRunbook> missingRunbooks(int limit) {
        return jdbc.sql(MISSING_RUNBOOKS)
                .param("diagnosed", IncidentStatus.DIAGNOSED.name())
                .param("refused", IncidentStatus.NOT_ENOUGH_EVIDENCE.name())
                .param("limit", limit)
                .query(PostgresIncidentStore::missingRunbook)
                .list();
    }

    private static MissingRunbook missingRunbook(ResultSet row, int rowNumber) throws SQLException {
        return new MissingRunbook(
                row.getString("name"),
                row.getString("service"),
                row.getLong("refusals"),
                instant(row, "first_seen"),
                instant(row, "last_seen"),
                row.getObject("latest_incident", UUID.class));
    }

    private Incident incident(ResultSet row, int rowNumber) throws SQLException {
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
                conclusion(IncidentStatus.valueOf(row.getString("status")), row.getString("diagnosis")),
                row.getObject("announced_at") != null,
                instant(row, "received_at"));
    }

    private Conclusion conclusion(IncidentStatus status, String diagnosis) {
        if (status == IncidentStatus.PENDING) {
            return null;
        }
        return new Conclusion(status, diagnosis == null ? null : json.readValue(diagnosis, Diagnosis.class));
    }

    /** The driver does not accept an {@link Instant}. */
    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }
}
