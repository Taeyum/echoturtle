-- V32 실시간 쓰레기 감지 이미지 URL 저장
-- Jetson/IoT 감지 payload가 제공하는 이미지 URL을 사용자 업로드 사진과 분리해서 보관한다.

ALTER TABLE trash_detection
    ADD COLUMN IF NOT EXISTS image_url TEXT;

CREATE INDEX IF NOT EXISTS idx_trash_detection_raid_class_image
    ON trash_detection (raid_id, class_id, observed_at DESC)
    WHERE image_url IS NOT NULL;
