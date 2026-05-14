-- raid 별 쓰레기 종류 집계 테이블.
-- robot-collection-service 가 발행하는 turtle.collection.recorded.v1 이벤트를 기반으로
-- engagement-service 가 raid 별 trash_type 카운트를 UPSERT 방식으로 누적한다.
-- PK: (raid_id, trash_type) 복합키. trash_type 은 6종 로봇 수거 분류에 한정한다.
-- TrashReportType (9종 IoT vision) 과는 별개의 집계 단위이다.
-- raid_id 단일 컬럼 조회는 PK left-prefix 가 이미 처리하므로 별도 index 를 두지 않는다.

CREATE TABLE engagement.raid_trash_summary (
    raid_id    UUID         NOT NULL,
    trash_type VARCHAR(16)  NOT NULL,
    count      INT          NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (raid_id, trash_type),
    CONSTRAINT raid_trash_summary_chk
        CHECK (trash_type IN ('PLASTIC', 'METAL', 'PAPER', 'GLASS', 'ORGANIC', 'OTHER'))
);
