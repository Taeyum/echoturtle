-- =====================================================
-- MSA robot-collection-service — Schema
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V001__init_schema.sql
-- -----------------------------------------------------
-- PostGIS extension 생성은 infra init / DB bootstrap (운영) 단계의 책임이며 본 service Flyway 에서 다루지 않는다.
-- 로컬 환경은 docker-compose 의 postgis 이미지 또는 별도 init script 가 미리 EXTENSION 을 생성한다.
-- JDBC URL 의 currentSchema=robot_collection 옵션은 매 connection 마다 search_path 를 robot_collection 으로
-- 설정하여 public schema 에 설치된 PostGIS 의 GEOGRAPHY/GEOMETRY 타입이 unqualified 참조 시
-- "type geography does not exist" 오류를 일으킨다. migration 시작에 public 을 명시 추가하여 해결한다.
SET LOCAL search_path TO robot_collection, public;

CREATE SCHEMA IF NOT EXISTS robot_collection;

CREATE TABLE robot_collection.collection_events (
  id           UUID          PRIMARY KEY,
  raid_id      UUID          NULL,
  robot_id     UUID          NULL,
  user_id      UUID          NULL,
  source       VARCHAR(16)   NOT NULL,
  trash_type   VARCHAR(16)   NOT NULL,
  count        INT           NOT NULL DEFAULT 1,
  weight_g     INT           NULL,
  location     GEOGRAPHY(Point,4326) NULL,
  collected_at TIMESTAMPTZ   NOT NULL,
  created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
  CONSTRAINT source_chk CHECK (source IN ('ROBOT_AUTO', 'CITIZEN_REPORT')),
  CONSTRAINT trash_chk  CHECK (trash_type IN ('PLASTIC', 'METAL', 'PAPER', 'GLASS', 'ORGANIC', 'OTHER')),
  CONSTRAINT count_chk  CHECK (count >= 1),
  CONSTRAINT source_actor_consistency CHECK (
    (source = 'ROBOT_AUTO'      AND robot_id IS NOT NULL) OR
    (source = 'CITIZEN_REPORT'  AND user_id  IS NOT NULL)
  )
);

-- GIST 인덱스는 location 이 NULL 인 row 를 자동 제외한다 (PostGIS 기본).
CREATE INDEX collection_events_loc_gist  ON robot_collection.collection_events USING GIST(location);
CREATE INDEX collection_events_raid_idx  ON robot_collection.collection_events(raid_id);


-- -----------------------------------------------------
-- source: V002__heatmap_tiles.sql
-- -----------------------------------------------------
-- robot-collection-service V002: heatmap_tiles 집계 테이블 신설
-- HeatmapTile entity (HeatmapTileId 4-column EmbeddedId) 와 1:1 매핑
-- 컬럼/CHECK 제약은 V001 의 collection_events trash_chk 와 동일한 값 집합 유지

CREATE TABLE robot_collection.heatmap_tiles (
  tile_id      VARCHAR(40)          NOT NULL,
  tile_day     DATE                 NOT NULL,
  raid_id      UUID                 NOT NULL,
  trash_type   VARCHAR(40)          NOT NULL,
  tile_lat     DOUBLE PRECISION     NOT NULL,
  tile_lng     DOUBLE PRECISION     NOT NULL,
  count        INT                  NOT NULL DEFAULT 0,
  density      VARCHAR(8)           NOT NULL DEFAULT 'LOW',
  updated_at   TIMESTAMPTZ          NOT NULL DEFAULT now(),
  CONSTRAINT heatmap_tiles_pkey  PRIMARY KEY (tile_id, tile_day, raid_id, trash_type),
  CONSTRAINT heatmap_count_chk   CHECK (count >= 0),
  CONSTRAINT heatmap_density_chk CHECK (density IN ('LOW', 'MEDIUM', 'HIGH')),
  CONSTRAINT heatmap_trash_chk   CHECK (trash_type IN ('PLASTIC', 'METAL', 'PAPER', 'GLASS', 'ORGANIC', 'OTHER'))
);

CREATE INDEX heatmap_raid_day_idx ON robot_collection.heatmap_tiles (raid_id, tile_day);


-- -----------------------------------------------------
-- source: V003__add_updated_at_to_collection_events.sql
-- -----------------------------------------------------
-- CollectionEvent 가 BaseEntity 를 상속하면서 JPA 는 updated_at 컬럼을 매핑한다.
-- V001 collection_events 에는 created_at 만 존재하므로 JPA insert/select schema 정합을 위해 보강한다.
ALTER TABLE robot_collection.collection_events
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();


-- -----------------------------------------------------
-- source: V004__outbox_events.sql
-- -----------------------------------------------------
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


-- -----------------------------------------------------
-- source: V005__remove_citizen_report_artifacts.sql
-- -----------------------------------------------------
-- robot_collection.collection_events: CITIZEN_REPORT 잔재 제거 + IoT 로봇 자동 수거 전용 정합
-- Epic 07 Story 01 MR-3 followup — V001 schema 에 남아있던 CITIZEN_REPORT 허용 제약 및 user_id 컬럼 제거
ALTER TABLE robot_collection.collection_events DROP CONSTRAINT IF EXISTS source_actor_consistency;
ALTER TABLE robot_collection.collection_events DROP CONSTRAINT IF EXISTS source_chk;
ALTER TABLE robot_collection.collection_events ADD CONSTRAINT source_chk CHECK (source = 'ROBOT_AUTO');
ALTER TABLE robot_collection.collection_events DROP COLUMN IF EXISTS user_id;


-- -----------------------------------------------------
-- source: V006__add_raid_view.sql
-- -----------------------------------------------------
-- raid_view: engagement-service 의 raid lifecycle 이벤트를 소비하여 갱신되는 minimum projection.
-- id + raid_type + lifecycle_status 3 컬럼만 보유하여 robot_collection.cumulative/official-count
-- 쿼리의 JOIN 조건(raid_type = 'OFFICIAL') 을 충족한다.
--
-- 운영 backfill 노트:
--   engagement-service 가 발행한 lifecycle 이벤트 이전의 기존 raid 는 이 테이블에 row 가 없다.
--   최초 배포 후 engagement.raids 에서 robot_collection.raid_view 로 다음 SQL 로 1회 동기화 필요
--   (engagement DB 와 robot-collection DB 가 같은 PG instance 인 경우):
--
--   INSERT INTO robot_collection.raid_view (id, raid_type, lifecycle_status, updated_at)
--   SELECT id,
--          raid_type,
--          status,
--          now()
--   FROM engagement.raids
--   ON CONFLICT (id) DO NOTHING;
--
--   cross-PG instance 인 경우 pg_dump --data-only --table=engagement.raids 후 변환 필요.
--   본 마이그레이션 scope 외.

CREATE TABLE IF NOT EXISTS robot_collection.raid_view
(
    id               UUID        NOT NULL,
    raid_type        VARCHAR(16) NOT NULL,
    lifecycle_status VARCHAR(16) NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT raid_view_pk PRIMARY KEY (id),
    CONSTRAINT raid_view_raid_type_chk
        CHECK (raid_type IN ('OFFICIAL', 'CITIZEN')),
    CONSTRAINT raid_view_lifecycle_status_chk
        CHECK (lifecycle_status IN ('SCHEDULED', 'ACTIVE', 'COMPLETED', 'CANCELLED'))
);

CREATE INDEX IF NOT EXISTS idx_raid_view_raid_type
    ON robot_collection.raid_view (raid_type);


-- -----------------------------------------------------
-- source: V007__add_trash_detection.sql
-- -----------------------------------------------------
-- =====================================================
-- V007 trash_detection 도메인 상태 테이블 추가
-- - robot-collection-service 로컬 read model
-- - UNIQUE (device_id, trash_id): at-least-once 중복 수신 dedup
-- - raid_id NULL: 수신 시점에 RobotDevice.currentRaidId attach. raid_view FK 없음 (cross-service eventual consistency)
-- - 모든 PK: UUID v4 (UUID.randomUUID, @PrePersist 발급) — UUIDv7 은 JUG 의존성 추가 후 별도 follow-up
-- =====================================================

CREATE TABLE IF NOT EXISTS robot_collection.trash_detection
(
    id               UUID             NOT NULL,
    trash_id         VARCHAR(64)      NOT NULL,
    device_id        VARCHAR(32)      NOT NULL,
    raid_id          UUID             NULL,
    class_id         INT              NOT NULL,
    class_name       VARCHAR(64)      NOT NULL,
    detection_status VARCHAR(16)      NOT NULL,
    confidence       NUMERIC(5, 4)    NOT NULL,
    position_x       DOUBLE PRECISION NOT NULL,
    position_y       DOUBLE PRECISION NOT NULL,
    position_z       DOUBLE PRECISION NOT NULL,
    size_w           DOUBLE PRECISION NULL,
    size_h           DOUBLE PRECISION NULL,
    size_d           DOUBLE PRECISION NULL,
    image_url        TEXT             NULL,
    observed_at      TIMESTAMPTZ      NOT NULL,
    received_at      TIMESTAMPTZ      NOT NULL DEFAULT now(),
    created_at       TIMESTAMPTZ      NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ      NOT NULL DEFAULT now(),

    CONSTRAINT trash_detection_pk
        PRIMARY KEY (id),
    CONSTRAINT trash_detection_status_chk
        CHECK (detection_status IN ('DETECTED', 'TRACKED', 'LOST')),
    CONSTRAINT trash_detection_confidence_chk
        CHECK (confidence >= 0 AND confidence <= 1),
    CONSTRAINT uq_trash_detection_device_trash_id
        UNIQUE (device_id, trash_id)
);

-- raid 단위 누적 집계 최적화 (LOST 제외 카운트)
CREATE INDEX IF NOT EXISTS idx_trash_detection_raid_id
    ON robot_collection.trash_detection (raid_id);

-- 시각 기준 조회 최적화
CREATE INDEX IF NOT EXISTS idx_trash_detection_observed_at
    ON robot_collection.trash_detection (observed_at DESC);


-- -----------------------------------------------------
-- source: V008__correct_trash_detection_schema.sql
-- -----------------------------------------------------
-- =====================================================
-- V008 trash_detection 스키마 보정
-- - V007 에서 wire 정합이 맞지 않던 컬럼명 · 타입 · 누락 컬럼 보정
-- - monolithic V27/V30/V31/V32 정합 기준
-- - V007 파일 직접 수정 금지 (Expand-Contract: ALTER 로만 보정)
-- =====================================================

-- ---------------------------------------------------
-- 1. size 컬럼명 wire 정합 보정
--    V007: size_w / size_h / size_d
--    monolithic V27 기준: size_dx / size_dy / size_dz
-- ---------------------------------------------------
ALTER TABLE robot_collection.trash_detection
    RENAME COLUMN size_w TO size_dx;

ALTER TABLE robot_collection.trash_detection
    RENAME COLUMN size_h TO size_dy;

ALTER TABLE robot_collection.trash_detection
    RENAME COLUMN size_d TO size_dz;

-- ---------------------------------------------------
-- 2. position_frame_id 컬럼 추가 (monolithic V27 누락)
--    wire payload 의 frame_id 필드 수용
--    기존 row 는 'map' 으로 backfill 후 NOT NULL 유지
-- ---------------------------------------------------
ALTER TABLE robot_collection.trash_detection
    ADD COLUMN position_frame_id VARCHAR(32) NOT NULL DEFAULT 'map';

-- ---------------------------------------------------
-- 3. detection_status 길이 확장 (16 → 32)
--    monolithic V27: VARCHAR(32). V007 에서 16 으로 짧게 선언됨
--    CHECK constraint 는 V007 그대로 유지 (값 집합 불변)
-- ---------------------------------------------------
ALTER TABLE robot_collection.trash_detection
    ALTER COLUMN detection_status TYPE VARCHAR(32);

-- ---------------------------------------------------
-- 4. 누락 인덱스 5종 (monolithic V27/V30/V31/V32 답습)
-- ---------------------------------------------------

-- (detection_status, observed_at DESC) — 상태·시각 기준 조회 (V27)
CREATE INDEX IF NOT EXISTS idx_trash_detection_status_observed
    ON robot_collection.trash_detection (detection_status, observed_at DESC);

-- (device_id, observed_at DESC) — 기기·시각 기준 조회 (V27)
CREATE INDEX IF NOT EXISTS idx_trash_detection_device_observed
    ON robot_collection.trash_detection (device_id, observed_at DESC);

-- (raid_id, class_id) — record detail 9종 raw aggregate 쿼리 최적화 (V30)
CREATE INDEX IF NOT EXISTS idx_trash_detection_raid_class
    ON robot_collection.trash_detection (raid_id, class_id);

-- (raid_id, id) — Last-Event-ID replay 쿼리 최적화 (V31)
CREATE INDEX IF NOT EXISTS idx_trash_detection_raid_id_id
    ON robot_collection.trash_detection (raid_id, id);

-- (raid_id, class_id, observed_at DESC) WHERE image_url IS NOT NULL — 이미지 있는 항목만 (V32)
CREATE INDEX IF NOT EXISTS idx_trash_detection_raid_class_image
    ON robot_collection.trash_detection (raid_id, class_id, observed_at DESC)
    WHERE image_url IS NOT NULL;


-- -----------------------------------------------------
-- source: V009__fix_confidence_column_type.sql
-- -----------------------------------------------------
-- =====================================================
-- V009 confidence 컬럼 타입 보정
-- - V007: NUMERIC(5,4) — Hibernate schema-validation 시 float(53) 기대로 검증 실패
-- - Entity 필드: double confidence → Hibernate JDBC type: float(53) (DOUBLE PRECISION)
-- - Expand-Contract 원칙: V007 직접 수정 금지, ALTER 로만 보정
-- =====================================================

ALTER TABLE robot_collection.trash_detection
    ALTER COLUMN confidence TYPE DOUBLE PRECISION
        USING confidence::DOUBLE PRECISION;


-- -----------------------------------------------------
-- source: V010__processed_event_id.sql
-- -----------------------------------------------------
-- Kafka consumer 멱등성 보장용 processed_event_id 테이블.
-- event_id (CloudEvents 봉투 id 필드) 를 PK 로 삽입하여 중복 처리를 차단한다.
-- at-least-once 환경에서 동일 이벤트가 재전달되면 INSERT 가 PK 충돌로 실패하고
-- consumer 는 silent skip 처리한다.

CREATE TABLE IF NOT EXISTS robot_collection.processed_event_id (
    event_id     UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_rc_processed_event_id PRIMARY KEY (event_id)
);

