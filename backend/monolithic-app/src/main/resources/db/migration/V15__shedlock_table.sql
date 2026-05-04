-- =====================================================
-- V15: ShedLock 분산락 테이블
--
-- k3s 멀티 파드 환경에서 @Scheduled cron이 단일 파드에서만 실행되도록 한다.
-- shedlock-provider-jdbc-template 5.x 표준 스키마 (PostgreSQL).
-- =====================================================

CREATE TABLE shedlock (
    name        VARCHAR(64)              NOT NULL,
    lock_until  TIMESTAMP WITH TIME ZONE NOT NULL,
    locked_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    locked_by   VARCHAR(255)             NOT NULL,
    PRIMARY KEY (name)
);
