-- =====================================================
-- V28 robot_command_ack — append-only ack dedup 테이블
-- - command_id UNIQUE 제약으로 중복 ack 차단 (ON CONFLICT DO NOTHING)
-- - 모든 PK: UUIDv7 (애플리케이션에서 발급)
-- - FK 없음 — 현재 모놀리식 단계 단순화
-- =====================================================

CREATE TABLE robot_command_ack (
    id          UUID         PRIMARY KEY,
    command_id  UUID         NOT NULL,
    device_id   VARCHAR(32)  NOT NULL,
    robot_id    UUID,
    result      VARCHAR(16)  NOT NULL,
    reason      TEXT,
    observed_at TIMESTAMPTZ  NOT NULL,
    received_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT robot_command_ack_result_chk
        CHECK (result IN ('ACK','NACK','TIMEOUT'))
);

-- command_id UNIQUE — at-least-once 중복 수신 차단 (dedup key)
CREATE UNIQUE INDEX uq_robot_command_ack_command_id
    ON robot_command_ack (command_id);

-- device_id + 최신 ack 조회 최적화
CREATE INDEX idx_robot_command_ack_device_observed
    ON robot_command_ack (device_id, observed_at DESC);
