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
