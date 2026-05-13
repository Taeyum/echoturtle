-- chat-media-service outbox_events + processed_events schema
-- common-event OutboxEntity 매핑 테이블 + Consumer 멱등성 처리 테이블

SET search_path TO chat;

-- 시퀀스를 테이블보다 먼저 생성해야 DEFAULT nextval() 참조가 유효하다
CREATE SEQUENCE IF NOT EXISTS outbox_events_id_seq
    START WITH 1
    INCREMENT BY 50
    NO MAXVALUE
    CACHE 50;

-- Transactional Outbox 패턴 테이블
-- common-event OutboxEntity 와 1:1 매핑
CREATE TABLE IF NOT EXISTS outbox_events (
    id               BIGINT       NOT NULL DEFAULT nextval('outbox_events_id_seq'),
    aggregate_type   VARCHAR(100) NOT NULL,
    aggregate_id     VARCHAR(36)  NOT NULL,
    topic            VARCHAR(200) NOT NULL,
    event_type       VARCHAR(200) NOT NULL,
    payload          TEXT         NOT NULL,
    partition_key    VARCHAR(36)  NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL,
    published_at     TIMESTAMPTZ,
    version          BIGINT       NOT NULL DEFAULT 0,
    traceparent      VARCHAR(64),
    correlation_id   VARCHAR(64),
    CONSTRAINT outbox_events_pkey PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_outbox_unpublished
    ON outbox_events (created_at ASC)
    WHERE published_at IS NULL;

-- Consumer 멱등성 처리 테이블
-- CloudEvent id 기반으로 이미 처리한 이벤트를 중복 처리하지 않는다
CREATE TABLE IF NOT EXISTS processed_events (
    event_id         VARCHAR(36)  NOT NULL,
    topic            VARCHAR(200) NOT NULL,
    processed_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT processed_events_pkey PRIMARY KEY (event_id)
);

CREATE INDEX IF NOT EXISTS idx_processed_events_processed_at
    ON processed_events (processed_at DESC);
