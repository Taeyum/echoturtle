-- =====================================================
-- MSA chat-media-service — Schema
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V001__init_schema.sql
-- -----------------------------------------------------
-- chat-media-service 의 PostgreSQL schema 는 outbox / processed_events 등
-- cross-cutting infrastructure table 의 namespace 로 사용한다.
-- Schema 생성은 infra init / 운영 DB bootstrap 책임이다.
-- Photo / ChatMessage 본체와 TrashPhoto link 는 MongoDB collection 으로 보관한다.
-- V002 부터 chat schema 내부 infrastructure table 을 생성한다.


-- -----------------------------------------------------
-- source: V002__outbox_and_processed_events.sql
-- -----------------------------------------------------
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


-- -----------------------------------------------------
-- source: V003__shedlock_table.sql
-- -----------------------------------------------------
-- chat-media-service ShedLock table
-- common-infra SchedulingConfig uses the current schema (chat) through currentSchema=chat.

SET search_path TO chat;

CREATE TABLE IF NOT EXISTS shedlock (
    name        VARCHAR(64)  NOT NULL,
    lock_until  TIMESTAMP    NOT NULL,
    locked_at   TIMESTAMP    NOT NULL,
    locked_by   VARCHAR(255) NOT NULL,
    CONSTRAINT shedlock_pkey PRIMARY KEY (name)
);

