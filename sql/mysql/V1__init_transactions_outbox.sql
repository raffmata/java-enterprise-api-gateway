-- MySQL 8.0+ Production Schema for Idempotent Transaction Gateway & Outbox

CREATE TABLE IF NOT EXISTS api_transactions (
    transaction_id     CHAR(36) PRIMARY KEY,
    idempotency_key    VARCHAR(128) NOT NULL,
    request_hash       CHAR(64) NOT NULL,
    external_reference VARCHAR(64) NOT NULL,
    source_account     VARCHAR(40) NOT NULL,
    amount             DECIMAL(18, 4) NOT NULL,
    currency           CHAR(3) NOT NULL,
    status             VARCHAR(24) NOT NULL,
    created_at         TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_idempotency_key (idempotency_key),
    KEY idx_ext_ref_created (external_reference, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS outbox_events (
    event_id       CHAR(36) PRIMARY KEY,
    aggregate_id   CHAR(36) NOT NULL,
    routing_key    VARCHAR(128) NOT NULL,
    payload_json   JSON NOT NULL,
    status         ENUM('PENDING', 'PUBLISHED', 'DEAD_LETTERED') NOT NULL DEFAULT 'PENDING',
    attempts       INT NOT NULL DEFAULT 0,
    created_at     TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    published_at   TIMESTAMP(3) NULL,
    KEY idx_outbox_status_created (status, created_at),
    CONSTRAINT fk_outbox_tx FOREIGN KEY (aggregate_id) REFERENCES api_transactions (transaction_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
