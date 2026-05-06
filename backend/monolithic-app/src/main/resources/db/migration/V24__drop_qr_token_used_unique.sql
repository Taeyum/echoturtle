-- =====================================================
-- V13: qr_token_used 전역 unique 강등
--
-- active QR 세션은 여러 참여자가 같은 QR로 각각 인증할 수 있어야 한다.
-- V2의 partial UNIQUE INDEX는 이 모델과 충돌하므로 제거한다.
-- qr_token_used 컬럼은 감사 용도로 유지하되 raw 토큰이 아닌 해시 값을 저장한다.
-- =====================================================

DROP INDEX IF EXISTS uq_engagement_participation_qr_token_used;
