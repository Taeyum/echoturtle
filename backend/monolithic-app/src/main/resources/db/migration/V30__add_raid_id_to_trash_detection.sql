-- =====================================================
-- V30 trash_detection 의 raid 단위 그룹화 지원
-- - raid_id 컬럼 추가 (nullable) — MQTT 수신 시점에 RobotDevice.currentRaidId 를 attach
-- - (raid_id, class_id) 복합 인덱스 — record detail 응답의 9 종 raw aggregate 쿼리 최적화
-- - FK 없음 — 모놀리식 단계 단순화 (V27 와 동일 정책)
-- =====================================================

ALTER TABLE trash_detection
    ADD COLUMN raid_id UUID NULL;

CREATE INDEX idx_trash_detection_raid_class
    ON trash_detection (raid_id, class_id);
