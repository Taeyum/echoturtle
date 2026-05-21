-- =====================================================
-- V33 레이드별 쓰레기 유형 집계 projection 테이블
-- - CollectionRecordedEvent AFTER_COMMIT 리스너가 UPSERT로 증분
-- - GET /api/v1/raids/{raidId}/trash-summary 응답 소스
-- =====================================================

CREATE TABLE raid_trash_summary (
    raid_id    UUID        NOT NULL,
    trash_type TEXT        NOT NULL,
    count      INT         NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_raid_trash_summary PRIMARY KEY (raid_id, trash_type),
    CONSTRAINT chk_raid_trash_summary_trash_type
        CHECK (trash_type IN ('PLASTIC', 'METAL', 'PAPER', 'GLASS', 'ORGANIC', 'OTHER'))
);

CREATE INDEX raid_trash_summary_raid_idx ON raid_trash_summary (raid_id);
