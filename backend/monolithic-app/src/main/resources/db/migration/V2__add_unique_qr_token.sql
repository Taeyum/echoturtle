-- flyway:transaction:false
-- =====================================================
-- V1:99 engagement_participation 의 qr_token_used VARCHAR(255) NULLABLE 컬럼에 대한 부분 유니크 인덱스
-- V2 QR 토큰 재사용 방지 부분 유니크 인덱스
--
-- qr_token_used는 QR 인증 완료 시에만 값이 기록된다.
-- NULL(미인증 참여)은 유니크 제약 대상에서 제외하여
-- 복수의 미인증 참여가 동시에 존재할 수 있도록 허용한다.
-- 비-NULL 값에 대해서만 유일성을 보장하는 PostgreSQL 부분 유니크 인덱스를 사용한다.
--
-- CONCURRENTLY: 운영 환경 적용 시 테이블 잠금 없이 인덱스를 생성한다.
-- IF NOT EXISTS: 재실행(재배포) 시 오류 없이 멱등 동작한다.
-- =====================================================

CREATE UNIQUE INDEX CONCURRENTLY IF NOT EXISTS uq_engagement_participation_qr_token_used
    ON engagement_participation (qr_token_used)
    WHERE qr_token_used IS NOT NULL;
