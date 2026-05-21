-- robot-collection-service V002: heatmap_tiles 집계 테이블 신설
-- HeatmapTile entity (HeatmapTileId 4-column EmbeddedId) 와 1:1 매핑
-- 컬럼/CHECK 제약은 V001 의 collection_events trash_chk 와 동일한 값 집합 유지

CREATE TABLE robot_collection.heatmap_tiles (
  tile_id      VARCHAR(40)          NOT NULL,
  tile_day     DATE                 NOT NULL,
  raid_id      UUID                 NOT NULL,
  trash_type   VARCHAR(40)          NOT NULL,
  tile_lat     DOUBLE PRECISION     NOT NULL,
  tile_lng     DOUBLE PRECISION     NOT NULL,
  count        INT                  NOT NULL DEFAULT 0,
  density      VARCHAR(8)           NOT NULL DEFAULT 'LOW',
  updated_at   TIMESTAMPTZ          NOT NULL DEFAULT now(),
  CONSTRAINT heatmap_tiles_pkey  PRIMARY KEY (tile_id, tile_day, raid_id, trash_type),
  CONSTRAINT heatmap_count_chk   CHECK (count >= 0),
  CONSTRAINT heatmap_density_chk CHECK (density IN ('LOW', 'MEDIUM', 'HIGH')),
  CONSTRAINT heatmap_trash_chk   CHECK (trash_type IN ('PLASTIC', 'METAL', 'PAPER', 'GLASS', 'ORGANIC', 'OTHER'))
);

CREATE INDEX heatmap_raid_day_idx ON robot_collection.heatmap_tiles (raid_id, tile_day);
