-- robot_collection.collection_events: CITIZEN_REPORT 잔재 제거 + IoT 로봇 자동 수거 전용 정합
-- Epic 07 Story 01 MR-3 followup — V001 schema 에 남아있던 CITIZEN_REPORT 허용 제약 및 user_id 컬럼 제거
ALTER TABLE robot_collection.collection_events DROP CONSTRAINT IF EXISTS source_actor_consistency;
ALTER TABLE robot_collection.collection_events DROP CONSTRAINT IF EXISTS source_chk;
ALTER TABLE robot_collection.collection_events ADD CONSTRAINT source_chk CHECK (source = 'ROBOT_AUTO');
ALTER TABLE robot_collection.collection_events DROP COLUMN IF EXISTS user_id;
