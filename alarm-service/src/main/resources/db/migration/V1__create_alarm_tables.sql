CREATE TABLE alarm_state (
    sensor_id          BIGINT PRIMARY KEY,
    condition          VARCHAR(16) NOT NULL,
    last_boot_counter  BIGINT      NOT NULL,
    last_sequence      BIGINT      NOT NULL,
    last_timestamp     TIMESTAMPTZ
);

CREATE TABLE outbox (
    id            BIGSERIAL    PRIMARY KEY,
    event_id      VARCHAR(100) NOT NULL,
    message_key   VARCHAR(32)  NOT NULL,
    payload       TEXT         NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at  TIMESTAMPTZ
);

CREATE INDEX outbox_unpublished ON outbox (id) WHERE published_at IS NULL;