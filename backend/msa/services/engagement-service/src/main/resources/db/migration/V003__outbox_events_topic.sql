-- outbox_events.topic 컬럼 신규 — Kafka topic 과 CloudEvents ce_type 의미 분리.
-- 기존 outbox 모델은 event_type 단일 필드를 둘 다로 사용했으나 같은 lifecycle topic 안의
-- 서로 다른 도메인 이벤트(created/activated/completed/cancelled)를 consumer 가 ce_type 으로
-- 분기할 수 없는 결함이 발견되어 분리한다.
--
-- backfill safe 흐름 — 운영 outbox 에 미발행 row 가 남아 있어도 topic = '' (빈 문자열) 로
-- 적재되어 relay 가 빈 topic 으로 Kafka 발행을 시도하는 사고를 차단한다.
--   1) ADD COLUMN topic VARCHAR(200) (nullable)
--   2) UPDATE topic = event_type (기존 row 의 topic 을 event_type 값으로 backfill —
--      현재 모델에서 event_type 이 topic 역할도 겸했으므로 동일 값으로 안전)
--   3) ALTER COLUMN topic SET NOT NULL (이후 application 코드는 항상 topic 을 채우도록 강제)
ALTER TABLE engagement.outbox_events
    ADD COLUMN topic VARCHAR(200);

UPDATE engagement.outbox_events
   SET topic = event_type
 WHERE topic IS NULL;

ALTER TABLE engagement.outbox_events
    ALTER COLUMN topic SET NOT NULL;
