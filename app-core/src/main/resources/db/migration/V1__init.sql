-- Esquema inicial. Los instantes se guardan como epoch en milisegundos (INTEGER) para evitar ambiguedades de SQLite.
CREATE TABLE case_file (
    id           TEXT PRIMARY KEY,
    title        TEXT    NOT NULL,
    description  TEXT    NOT NULL,
    status       TEXT    NOT NULL,
    status_detail TEXT,
    created_at   INTEGER NOT NULL,
    updated_at   INTEGER NOT NULL
);

CREATE TABLE evidence (
    id                TEXT PRIMARY KEY,
    case_id           TEXT    NOT NULL REFERENCES case_file(id),
    kind              TEXT    NOT NULL,
    original_name     TEXT    NOT NULL,
    stored_name       TEXT,
    mime_type         TEXT    NOT NULL,
    size_bytes        INTEGER NOT NULL,
    sha256            TEXT    NOT NULL,
    text_content      TEXT,
    extraction_json   TEXT,
    extraction_status TEXT    NOT NULL,
    added_at          INTEGER NOT NULL
);
CREATE INDEX idx_evidence_case ON evidence(case_id);

CREATE TABLE investigation (
    id             TEXT PRIMARY KEY,
    case_id        TEXT    NOT NULL REFERENCES case_file(id),
    status         TEXT    NOT NULL,
    trigger_reason TEXT    NOT NULL,
    started_at     INTEGER NOT NULL,
    finished_at    INTEGER,
    rounds         INTEGER NOT NULL,
    verdict        TEXT,
    overall_risk   TEXT    NOT NULL,
    assessment     TEXT,
    limitations_json     TEXT,
    contradictions_json  TEXT,
    errors_json          TEXT
);
CREATE INDEX idx_investigation_case ON investigation(case_id);

CREATE TABLE agent_task (
    id               TEXT PRIMARY KEY,
    investigation_id TEXT    NOT NULL REFERENCES investigation(id),
    case_id          TEXT    NOT NULL,
    agent            TEXT    NOT NULL,
    kind             TEXT    NOT NULL,
    round            INTEGER NOT NULL,
    state            TEXT    NOT NULL,
    a2a_task_id      TEXT,
    context_id       TEXT,
    correlation_id   TEXT    NOT NULL,
    summary          TEXT,
    error            TEXT,
    created_at       INTEGER NOT NULL,
    updated_at       INTEGER NOT NULL
);
CREATE INDEX idx_task_case ON agent_task(case_id);

CREATE TABLE finding (
    id               TEXT PRIMARY KEY,
    investigation_id TEXT    NOT NULL REFERENCES investigation(id),
    case_id          TEXT    NOT NULL,
    round            INTEGER NOT NULL,
    claim_id         TEXT    NOT NULL,
    evidence_id      TEXT,
    claim_type       TEXT    NOT NULL,
    subject          TEXT,
    claim            TEXT    NOT NULL,
    status           TEXT    NOT NULL,
    risk             TEXT    NOT NULL,
    sources_json     TEXT,
    agent            TEXT    NOT NULL,
    analyzed_at      INTEGER NOT NULL,
    explanation      TEXT    NOT NULL,
    limitations_json TEXT,
    superseded       INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX idx_finding_case ON finding(case_id);

CREATE TABLE verification (
    id         TEXT PRIMARY KEY,
    finding_id TEXT    NOT NULL REFERENCES finding(id),
    tool       TEXT    NOT NULL,
    input      TEXT,
    outcome    TEXT,
    success    INTEGER NOT NULL,
    detail     TEXT,
    at         INTEGER NOT NULL
);
CREATE INDEX idx_verification_finding ON verification(finding_id);

CREATE TABLE investigation_event (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    case_id          TEXT    NOT NULL,
    investigation_id TEXT,
    type             TEXT    NOT NULL,
    correlation_id   TEXT,
    agent            TEXT,
    message          TEXT    NOT NULL,
    payload_json     TEXT,
    at               INTEGER NOT NULL
);
CREATE INDEX idx_event_case ON investigation_event(case_id, id);
