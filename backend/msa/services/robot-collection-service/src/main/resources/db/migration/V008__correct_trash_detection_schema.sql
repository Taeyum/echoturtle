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
