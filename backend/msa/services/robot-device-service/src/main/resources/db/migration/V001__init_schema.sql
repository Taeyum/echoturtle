-- robot_device 스키마 초기화
-- robot-device-service 소유 테이블: robot_device, outbox_events, shedlock

CREATE SCHEMA IF NOT EXISTS robot_device;

-- ── Robot Device ──────────────────────────────────────────────────────────────
-- 로봇 디바이스 SoR 테이블.
-- created_at / updated_at : BaseEntity JPA Auditing 컬럼
-- UUIDv7 PK 는 애플리케이션(UuidV7Generator)에서 발급한다.
CREATE TABLE IF NOT EXISTS robot_device.robot_device (
    id               UUID         PRIMARY KEY,
    robot_code       VARCHAR(40)  NOT NULL UNIQUE,
    serial_number    VARCHAR(64)  NOT NULL UNIQUE,
    name             VARCHAR(80)  NOT NULL,
    status           VARCHAR(16)  NOT NULL
                         CONSTRAINT robot_device_status_check
                         CHECK (status IN ('IDLE','COLLECTING','MOVING','CHARGING','OFFLINE','ERROR')),
    battery_percent  INTEGER      NULL
                         CONSTRAINT robot_device_battery_range
                         CHECK (battery_percent IS NULL OR battery_percent BETWEEN 0 AND 100),
    location_lat     DOUBLE PRECISION NULL,
    location_lng     DOUBLE PRECISION NULL,
    current_raid_id  UUID         NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS rd_status_idx
    ON robot_device.robot_device (status);

CREATE INDEX IF NOT EXISTS rd_current_raid_idx
    ON robot_device.robot_device (current_raid_id)
    WHERE current_raid_id IS NOT NULL;

-- ── Outbox Events ─────────────────────────────────────────────────────────────
-- Transactional Outbox 패턴 메시지 저장 테이블 (common-event OutboxEntity).
-- SEQUENCE 전략으로 JPA batch insert 를 지원한다.
CREATE SEQUENCE IF NOT EXISTS robot_device.outbox_events_id_seq
    START WITH 1
    INCREMENT BY 50;

CREATE TABLE IF NOT EXISTS robot_device.outbox_events (
    id              BIGINT       PRIMARY KEY DEFAULT nextval('robot_device.outbox_events_id_seq'),
    aggregate_type  VARCHAR(100) NOT NULL,
    aggregate_id    VARCHAR(36)  NOT NULL,
    event_type      VARCHAR(200) NOT NULL,
    payload         TEXT         NOT NULL,
    partition_key   VARCHAR(36)  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at    TIMESTAMPTZ  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    traceparent     VARCHAR(64)  NULL,
    correlation_id  VARCHAR(64)  NULL
);

CREATE INDEX IF NOT EXISTS outbox_unpublished_idx
    ON robot_device.outbox_events (created_at)
    WHERE published_at IS NULL;

-- ── ShedLock ──────────────────────────────────────────────────────────────────
-- PollingOutboxRelay multi-pod 중복 방어용 분산 락 테이블.
CREATE TABLE IF NOT EXISTS robot_device.shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMPTZ  NOT NULL,
    locked_at  TIMESTAMPTZ  NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);
