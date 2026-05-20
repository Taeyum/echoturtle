-- =====================================================
-- V009 confidence 컬럼 타입 보정
-- - V007: NUMERIC(5,4) — Hibernate schema-validation 시 float(53) 기대로 검증 실패
-- - Entity 필드: double confidence → Hibernate JDBC type: float(53) (DOUBLE PRECISION)
-- - Expand-Contract 원칙: V007 직접 수정 금지, ALTER 로만 보정
-- =====================================================

ALTER TABLE robot_collection.trash_detection
    ALTER COLUMN confidence TYPE DOUBLE PRECISION
        USING confidence::DOUBLE PRECISION;
