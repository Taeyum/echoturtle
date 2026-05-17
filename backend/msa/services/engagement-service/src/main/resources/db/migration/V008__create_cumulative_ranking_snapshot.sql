-- engagement_cumulative_ranking_snapshot 테이블 신설.
-- monolithic-app V12__rename_ranking_snapshot_to_cumulative.sql 최종 스키마를 기준으로 생성한다.
-- (snapshot_date, user_id) 복합 PK, KST 00:00 스케줄러가 매일 갱신한다.

CREATE TABLE IF NOT EXISTS engagement.engagement_cumulative_ranking_snapshot (
    snapshot_date DATE        NOT NULL,
    user_id       UUID        NOT NULL,
    rank          INTEGER     NOT NULL,
    points        INTEGER     NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_cumulative_ranking_snapshot PRIMARY KEY (snapshot_date, user_id)
);

CREATE INDEX IF NOT EXISTS cumulative_ranking_snapshot_points_idx
    ON engagement.engagement_cumulative_ranking_snapshot (snapshot_date, points DESC);
