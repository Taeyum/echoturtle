-- =====================================================
-- V31 trash_detection replay 쿼리 복합 인덱스
-- - (raid_id, id) 복합 인덱스 — Last-Event-ID replay 쿼리 최적화
--   (raidId = ? AND id > ? AND detection_status <> 'LOST' ORDER BY id ASC LIMIT 100)
-- =====================================================

CREATE INDEX IF NOT EXISTS idx_trash_detection_raid_id_id
    ON trash_detection (raid_id, id);
