-- PostGIS extension 생성은 infra init / DB bootstrap (운영) 단계의 책임이며 본 service Flyway 에서 다루지 않는다.
-- 로컬 환경은 docker-compose 의 postgis 이미지 또는 별도 init script 가 미리 EXTENSION 을 생성한다.
-- JDBC URL 의 currentSchema=robot_collection 옵션은 매 connection 마다 search_path 를 robot_collection 으로
-- 설정하여 public schema 에 설치된 PostGIS 의 GEOGRAPHY/GEOMETRY 타입이 unqualified 참조 시
-- "type geography does not exist" 오류를 일으킨다. migration 시작에 public 을 명시 추가하여 해결한다.
SET LOCAL search_path TO robot_collection, public;

CREATE SCHEMA IF NOT EXISTS robot_collection;

CREATE TABLE robot_collection.collection_events (
  id           UUID          PRIMARY KEY,
  raid_id      UUID          NULL,
  robot_id     UUID          NULL,
  user_id      UUID          NULL,
  source       VARCHAR(16)   NOT NULL,
  trash_type   VARCHAR(16)   NOT NULL,
  count        INT           NOT NULL DEFAULT 1,
  weight_g     INT           NULL,
  location     GEOGRAPHY(Point,4326) NULL,
  collected_at TIMESTAMPTZ   NOT NULL,
  created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
  CONSTRAINT source_chk CHECK (source IN ('ROBOT_AUTO', 'CITIZEN_REPORT')),
  CONSTRAINT trash_chk  CHECK (trash_type IN ('PLASTIC', 'METAL', 'PAPER', 'GLASS', 'ORGANIC', 'OTHER')),
  CONSTRAINT count_chk  CHECK (count >= 1),
  CONSTRAINT source_actor_consistency CHECK (
    (source = 'ROBOT_AUTO'      AND robot_id IS NOT NULL) OR
    (source = 'CITIZEN_REPORT'  AND user_id  IS NOT NULL)
  )
);

-- GIST 인덱스는 location 이 NULL 인 row 를 자동 제외한다 (PostGIS 기본).
CREATE INDEX collection_events_loc_gist  ON robot_collection.collection_events USING GIST(location);
CREATE INDEX collection_events_raid_idx  ON robot_collection.collection_events(raid_id);
