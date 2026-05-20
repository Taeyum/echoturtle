-- V003__create_notification_preferences.sql
-- notification_core 스키마에 사용자별 알림 수신 환경설정 테이블을 생성한다.
-- user_id UNIQUE 제약으로 사용자 1명당 1 row 를 보장한다.
-- MSA 분리 원칙: cross-service FK 를 갖지 않는다.

CREATE TABLE notification_core.notification_preferences
(
    id                          UUID        NOT NULL,
    user_id                     UUID        NOT NULL,
    raid_notification_enabled   BOOLEAN     NOT NULL DEFAULT TRUE,
    pickup_notification_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    report_notification_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    system_notification_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    marketing_enabled           BOOLEAN     NOT NULL DEFAULT FALSE,
    push_notification_enabled   BOOLEAN     NOT NULL DEFAULT TRUE,
    version                     INTEGER     NOT NULL DEFAULT 0,
    created_at                  TIMESTAMPTZ NOT NULL,
    updated_at                  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notification_preferences PRIMARY KEY (id),
    CONSTRAINT uq_notification_pref_user_id UNIQUE (user_id)
);

COMMENT ON TABLE notification_core.notification_preferences IS
    '사용자별 알림 수신 환경설정. user_id 당 1 row. idempotent get-or-create 로 관리.';
COMMENT ON COLUMN notification_core.notification_preferences.id IS
    '환경설정 ID (UUIDv7).';
COMMENT ON COLUMN notification_core.notification_preferences.user_id IS
    '사용자 ID. MSA 분리로 FK 없음. UNIQUE 제약으로 1 user = 1 row 보장.';
COMMENT ON COLUMN notification_core.notification_preferences.raid_notification_enabled IS
    '레이드(로봇 수거 작업) 관련 알림 수신 여부. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.pickup_notification_enabled IS
    '수거 완료 알림 수신 여부. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.report_notification_enabled IS
    '리포트/통계 알림 수신 여부. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.system_notification_enabled IS
    '시스템 공지 알림 수신 여부. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.marketing_enabled IS
    '마케팅/이벤트 알림 수신 여부. 기본 FALSE (opt-in).';
COMMENT ON COLUMN notification_core.notification_preferences.push_notification_enabled IS
    'Web Push 전체 수신 on/off. FALSE 이면 모든 push 발송 차단. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.version IS
    'Optimistic lock 버전.';
COMMENT ON COLUMN notification_core.notification_preferences.created_at IS
    '환경설정 최초 생성 시각.';
COMMENT ON COLUMN notification_core.notification_preferences.updated_at IS
    '환경설정 최종 변경 시각.';
