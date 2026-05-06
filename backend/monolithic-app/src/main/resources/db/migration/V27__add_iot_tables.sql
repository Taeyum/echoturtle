-- =====================================================
-- V27 IoT MQTT 도메인 테이블 추가
-- - MongoDB(이벤트 원본) + PostgreSQL(도메인 상태) 이중 저장 전략
-- - sensor dedup — trash_id UNIQUE constraint
-- - 모든 PK: UUIDv7 (애플리케이션에서 발급)
-- - FK 없음 — 현재 모놀리식 단계 단순화
-- =====================================================

-- =====================================================
-- 1. 쓰레기 검출 도메인 상태 테이블
-- =====================================================

CREATE TABLE trash_detection (
    id                  UUID         PRIMARY KEY,
    trash_id            VARCHAR(64)  NOT NULL,
    device_id           VARCHAR(32)  NOT NULL,
    class_id            INT          NOT NULL,
    class_name          VARCHAR(64)  NOT NULL,
    position_frame_id   VARCHAR(32)  NOT NULL,
    position_x          DOUBLE PRECISION NOT NULL,
    position_y          DOUBLE PRECISION NOT NULL,
    position_z          DOUBLE PRECISION NOT NULL,
    size_dx             DOUBLE PRECISION,
    size_dy             DOUBLE PRECISION,
    size_dz             DOUBLE PRECISION,
    confidence          NUMERIC(4, 3) NOT NULL,
    detection_status    VARCHAR(32)  NOT NULL,
    assigned_robot      VARCHAR(32),
    observed_at         TIMESTAMPTZ  NOT NULL,
    received_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT trash_detection_status_chk
        CHECK (detection_status IN ('DETECTED', 'TRACKED', 'LOST')),
    CONSTRAINT trash_detection_confidence_chk
        CHECK (confidence >= 0 AND confidence <= 1)
);

-- sensor dedup — at-least-once 중복 수신 차단
-- composite (device_id, trash_id) UNIQUE — payload trash_id 가 device-local sequence 인 경우를 허용
-- 다중 Jetson 환경에서 같은 날짜/sequence 충돌 방지. global ID 가 필요하면 firmware 측이 device prefix 부여
ALTER TABLE trash_detection
    ADD CONSTRAINT uq_trash_detection_device_trash_id UNIQUE (device_id, trash_id);

-- 쓰레기 상태·시각 기준 조회 최적화
CREATE INDEX idx_trash_detection_status_observed
    ON trash_detection (detection_status, observed_at DESC);

CREATE INDEX idx_trash_detection_device_observed
    ON trash_detection (device_id, observed_at DESC);

-- =====================================================
-- 2. 로봇 위치 최신 상태 테이블 (1 row per device)
-- =====================================================

CREATE TABLE robot_position (
    id          UUID         PRIMARY KEY,
    device_id   VARCHAR(32)  NOT NULL,
    frame_id    VARCHAR(32)  NOT NULL,
    x           DOUBLE PRECISION NOT NULL,
    y           DOUBLE PRECISION NOT NULL,
    z           DOUBLE PRECISION NOT NULL,
    yaw         DOUBLE PRECISION,
    observed_at TIMESTAMPTZ  NOT NULL,
    received_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- device_id 는 1 row per device UPSERT 기준키
CREATE UNIQUE INDEX uq_robot_position_device_id
    ON robot_position (device_id);

CREATE INDEX idx_robot_position_device_observed
    ON robot_position (device_id, observed_at DESC);

-- =====================================================
-- 3. 로봇 상태 최신 테이블 (1 row per device)
-- =====================================================

CREATE TABLE robot_status (
    id                UUID         PRIMARY KEY,
    device_id         VARCHAR(32)  NOT NULL,
    robot_state       VARCHAR(32)  NOT NULL,
    battery_pct       INT,
    reason            TEXT,
    observed_at       TIMESTAMPTZ  NOT NULL,
    received_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    status_ordered_at TIMESTAMPTZ  NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    -- RobotStatus state enum (LWT 포함)
    CONSTRAINT robot_status_state_chk
        CHECK (robot_state IN ('IDLE','MOVING','COLLECTING','CHARGING','ERROR','DISCONNECTED')),
    CONSTRAINT robot_status_battery_chk
        CHECK (battery_pct IS NULL OR (battery_pct >= 0 AND battery_pct <= 100))
);

-- device_id 는 1 row per device UPSERT 기준키
CREATE UNIQUE INDEX uq_robot_status_device_id
    ON robot_status (device_id);

CREATE INDEX idx_robot_status_device_observed
    ON robot_status (device_id, observed_at DESC);
