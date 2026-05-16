-- =============================================================================
-- user-service V006: notification_preferences.web_push_enabled 컬럼 추가
-- =============================================================================
-- ADR-976 (Web Push MSA 이전) - preference 소유권 user-service 유지.
-- notification-service 는 turtle.user.notification-preference.updated.v1
-- projection 으로 수신하여 fanout 직전 webPushEnabled=false 사용자 skip.
--
-- 기본값 TRUE: 기존 사용자도 Web Push 수신 활성으로 시작.
--   사용자가 명시적으로 OFF 토글 시 FALSE 로 변경.
-- =============================================================================

ALTER TABLE user_core.notification_preferences
    ADD COLUMN web_push_enabled BOOLEAN NOT NULL DEFAULT TRUE;

COMMENT ON COLUMN user_core.notification_preferences.web_push_enabled IS
    'Web Push 수신 활성화. notification-service 가 turtle.user.notification-preference.updated.v1 projection 으로 read replica 구축.';
