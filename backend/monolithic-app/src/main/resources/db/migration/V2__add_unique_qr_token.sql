-- =====================================================
-- V1:99 engagement_participation 의 qr_token_used VARCHAR(255) NULLABLE 컬럼에 대한 부분 유니크 인덱스
-- V2 QR 토큰 재사용 방지 부분 유니크 인덱스
--
-- qr_token_used는 QR 인증 완료 시에만 값이 기록된다.
-- NULL(미인증 참여)은 유니크 제약 대상에서 제외하여
-- 복수의 미인증 참여가 동시에 존재할 수 있도록 허용한다.
-- 비-NULL 값에 대해서만 유일성을 보장하는 PostgreSQL 부분 유니크 인덱스를 사용한다.
--
-- IF NOT EXISTS: 재실행(재배포) 시 오류 없이 멱등 동작한다.
--
-- 🟡 주의 (FU-022 / Issue #28):
--   원본 설계는 `CREATE UNIQUE INDEX CONCURRENTLY`였으나 Hibernate schema validation이 만든
--   idle-in-transaction connection과 PostgreSQL virtualxid ShareLock 경합으로 `./gradlew bootRun`
--   dev 기동이 무한 대기하는 문제 발생. MVP 단계에서 빈 테이블 기준 락 영향이 없으므로 CONCURRENTLY를
--   제거하여 즉시 완료되도록 한다.
--
--   📌 운영 재배포 전에는 반드시 V3로 `DROP INDEX ... ; CREATE UNIQUE INDEX CONCURRENTLY ...`
--   형태로 복원하여 테이블 잠금 없이 재생성하도록 한다 (FU 후속).
-- =====================================================

CREATE UNIQUE INDEX IF NOT EXISTS uq_engagement_participation_qr_token_used
    ON engagement_participation (qr_token_used)
    WHERE qr_token_used IS NOT NULL;
