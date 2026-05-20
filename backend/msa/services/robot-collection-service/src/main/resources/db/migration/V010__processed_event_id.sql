-- Kafka consumer 멱등성 보장용 processed_event_id 테이블.
-- event_id (CloudEvents 봉투 id 필드) 를 PK 로 삽입하여 중복 처리를 차단한다.
-- at-least-once 환경에서 동일 이벤트가 재전달되면 INSERT 가 PK 충돌로 실패하고
-- consumer 는 silent skip 처리한다.

CREATE TABLE IF NOT EXISTS robot_collection.processed_event_id (
    event_id     UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_rc_processed_event_id PRIMARY KEY (event_id)
);
