-- 사용자 활동 로그 테이블 — 마이페이지 '최근 활동' 의 SoR.
-- monolithic V1__init_schema.sql + V11__add_activity_log_dedup_key.sql 을 통합한 정의.
-- cross-service FK (REFERENCES users(id)) 는 제거 — user_id 는 application-level 정합 책임.

CREATE TABLE IF NOT EXISTS engagement.activity_log (
    id                    UUID         NOT NULL,
    user_id               UUID         NOT NULL,
    activity_type         VARCHAR(40)  NOT NULL,
    ref_id                UUID         NULL,
    earned_points         INTEGER      NOT NULL DEFAULT 0,
    point_policy_version  VARCHAR(20)  NULL,
    description           VARCHAR(255) NULL,
    dedup_key             VARCHAR(255) NULL,
    occurred_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_activity_log PRIMARY KEY (id)
);

-- UUIDv7 id DESC cursor pagination 최적화.
CREATE INDEX IF NOT EXISTS activity_log_user_id_desc_idx
    ON engagement.activity_log (user_id, id DESC);

-- dedup_key 가 NOT NULL 인 경우만 전역 UNIQUE — 중복 적재 차단 (멱등성 키).
-- BADGE_AWARDED 같이 dedup_key 가 NULL 인 row 는 중복 허용.
CREATE UNIQUE INDEX IF NOT EXISTS uq_activity_log_dedup_key
    ON engagement.activity_log (dedup_key)
    WHERE dedup_key IS NOT NULL;
