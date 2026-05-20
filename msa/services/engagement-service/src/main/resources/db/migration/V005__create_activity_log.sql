-- 사용자 활동 로그 테이블.
-- 레이드 참여, 레이드 완료 등 사용자 활동 이력을 저장한다.
-- PK: id (UUIDv7, 시간순 정렬 내재).
-- cursor pagination 을 위해 (user_id, id DESC) 복합 인덱스를 생성한다.
-- payload 는 활동 유형에 따라 다른 구조를 가지므로 JSONB 타입을 사용한다.

CREATE TABLE engagement.activity_log (
    id         UUID         NOT NULL,
    user_id    UUID         NOT NULL,
    type       VARCHAR(32)  NOT NULL,
    payload    JSONB        NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (id)
);

-- UUIDv7 cursor pagination 최적화: user_id 필터링 후 id 역순 정렬을 빠르게 처리
CREATE INDEX idx_activity_log_user_cursor
    ON engagement.activity_log (user_id, id DESC);
