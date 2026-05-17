-- raids 테이블에 active_qr_url 컬럼 추가.
-- host-qr GET endpoint 가 raw 토큰 없이 현재 QR URL 을 조회할 수 있도록
-- activate / reissue 시 URL 을 함께 저장한다.

ALTER TABLE engagement.raids
    ADD COLUMN active_qr_url VARCHAR(512) NULL;
