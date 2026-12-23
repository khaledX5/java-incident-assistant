CREATE TABLE incident (
    id          uuid        PRIMARY KEY DEFAULT uuidv7(),
    fingerprint text        NOT NULL,
    starts_at   timestamptz NOT NULL,
    name        text        NOT NULL,
    service     text,
    severity    text,
    summary     text,
    description text,
    status      text        NOT NULL,
    received_at timestamptz NOT NULL DEFAULT now(),
    -- Alertmanager repeats an alert for as long as it fires, always with the same start. When the
    -- problem comes back later the start is new, and so is the incident.
    UNIQUE (fingerprint, starts_at)
);
