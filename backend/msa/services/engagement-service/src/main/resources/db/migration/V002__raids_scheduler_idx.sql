-- 만료 SCHEDULED 자동 취소 / 만료 ACTIVE 자동 완료 scheduler 가 매 분 cron 으로 실행되는
-- query 패턴 (status + end_at < now ORDER BY id ASC) 의 인덱스 정합.
--
-- 기존 raids_status_start_idx (status, start_at DESC) 는 lifecycle 조회용이며,
-- scheduler 의 end_at < now 조건과 id ASC 정렬을 동시에 만족하지 못해 full table scan 위험이 있다.
CREATE INDEX IF NOT EXISTS raids_scheduler_idx
    ON engagement.raids (status, end_at, id);
