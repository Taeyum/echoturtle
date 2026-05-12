-- robot-collection-service V004: outbox_events 테이블 신설
-- common-event OutboxEntity / OutboxPublisher / PollingOutboxRelay 와 1:1 매핑
-- SEQUENCE 전략으로 JPA batch insert 활성화

CREATE SEQUENCE IF NOT EXISTS robot_collection.outbox_events_id_seq
    START WITH 1
    INCREMENT BY 50
    NO MINVALUE
    NO MAXVALUE
    CACHE 50;

CREATE TABLE robot_collection.outbox_events (
  id             BIGINT       NOT NULL DEFAULT nextval('robot_collection.outbox_events_id_seq'),
  aggregate_type VARCHAR(100) NOT NULL,
  aggregate_id   VARCHAR(36)  NOT NULL,
  topic          VARCHAR(200) NOT NULL,
  event_type     VARCHAR(200) NOT NULL,
  payload        TEXT         NOT NULL,
  partition_key  VARCHAR(36)  NOT NULL,
  created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
  published_at   TIMESTAMPTZ  NULL,
  version        BIGINT       NOT NULL DEFAULT 0,
  traceparent    VARCHAR(64)  NULL,
  correlation_id VARCHAR(64)  NULL,
  CONSTRAINT outbox_events_pkey PRIMARY KEY (id)
);

CREATE INDEX outbox_events_unpublished_idx ON robot_collection.outbox_events (created_at)
    WHERE published_at IS NULL;
