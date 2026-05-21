-- outbox_events.topic 컬럼 신규 — common-event OutboxEntity 의 topic 컬럼 신규 도입에 따른
-- robot_device schema 정합. 미적용 시 application 부팅 후 outbox insert / relay select 가
-- "column \"topic\" does not exist" SQL 오류를 일으킨다.
--
-- backfill safe 흐름 (engagement V003 와 동일):
--   1) ADD COLUMN topic VARCHAR(200) (nullable)
--   2) UPDATE topic = event_type (기존 row 의 topic 을 event_type 값으로 backfill —
--      robot-device-service 는 단일 이벤트 per topic 구조라 의미 동일)
--   3) ALTER COLUMN topic SET NOT NULL
ALTER TABLE robot_device.outbox_events
    ADD COLUMN topic VARCHAR(200);

UPDATE robot_device.outbox_events
   SET topic = event_type
 WHERE topic IS NULL;

ALTER TABLE robot_device.outbox_events
    ALTER COLUMN topic SET NOT NULL;
