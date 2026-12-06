-- PostgreSQL 15+ Production Schema for Idempotent Transaction Gateway & Outbox

CREATE TABLE IF NOT EXISTS api_transactions (
    transaction_id     UUID PRIMARY KEY,
    idempotency_key    VARCHAR(128) NOT NULL UNIQUE,
    request_hash       CHAR(64) NOT NULL,
    external_reference VARCHAR(64) NOT NULL,
    source_account     VARCHAR(40) NOT NULL,
    amount             NUMERIC(18, 4) NOT NULL CHECK (amount > 0),
    currency           CHAR(3) NOT NULL,
    status             VARCHAR(24) NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_api_transactions_ext_ref
    ON api_transactions (external_reference, created_at DESC);

CREATE TABLE IF NOT EXISTS outbox_events (
    event_id       UUID PRIMARY KEY,
    aggregate_id   UUID NOT NULL REFERENCES api_transactions (transaction_id),
    routing_key    VARCHAR(128) NOT NULL,
    payload_json   JSONB NOT NULL,
    status         VARCHAR(24) NOT NULL CHECK (status IN ('PENDING', 'PUBLISHED', 'DEAD_LETTERED')),
    attempts       INTEGER NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at   TIMESTAMPTZ
);

-- Partial index optimizes high-frequency outbox relay polling.
CREATE INDEX IF NOT EXISTS idx_outbox_pending
    ON outbox_events (created_at ASC)
    WHERE status = 'PENDING';
