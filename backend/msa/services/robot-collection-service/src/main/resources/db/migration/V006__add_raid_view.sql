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
