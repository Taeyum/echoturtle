-- CollectionEvent 가 BaseEntity 를 상속하면서 JPA 는 updated_at 컬럼을 매핑한다.
-- V001 collection_events 에는 created_at 만 존재하므로 JPA insert/select schema 정합을 위해 보강한다.
ALTER TABLE robot_collection.collection_events
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
