-- 누적 랭킹 스냅샷 테이블.
-- 정기적으로 계산된 사용자 누적 랭킹 스냅샷을 저장한다.
-- PK: (snapshot_at, user_id) 복합 PK — 동일 스냅샷 시각 내에서 user_id 로 단건 조회 가능.
-- rank / score 는 스냅샷 시각 기준 계산값이며 이후 변경되지 않는다.

CREATE TABLE engagement.cumulative_ranking_snapshot (
    snapshot_at TIMESTAMPTZ  NOT NULL,
    user_id     UUID         NOT NULL,
    rank        INT          NOT NULL,
    score       INT          NOT NULL DEFAULT 0,
    nickname    VARCHAR(64)  NOT NULL DEFAULT '',
    PRIMARY KEY (snapshot_at, user_id)
);

-- 최신 스냅샷 시각 조회 최적화
CREATE INDEX idx_cumulative_ranking_snapshot_at
    ON engagement.cumulative_ranking_snapshot (snapshot_at DESC);

-- 특정 스냅샷 시각 내 rank 기준 상위 N 조회 최적화
CREATE INDEX idx_cumulative_ranking_snapshot_rank
    ON engagement.cumulative_ranking_snapshot (snapshot_at, rank ASC);
