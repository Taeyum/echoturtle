-- -----------------------------------------------------------------------
-- MSA 로컬 부트스트랩: schema-per-service 초기화
-- DB: turtle / 관리자: turtle_admin
-- 운영(k3s) 환경에는 적용하지 않는다 — Infra 팀 담당 Helm chart 사용
--
-- 실행 순서 (fresh volume 안전):
--   1. 서비스별 Schema 생성
--   2. 서비스별 User 생성 (idempotent DO $$ block)
--   3. Schema GRANT (user 존재 후 실행)
--   4. PostGIS 확장 + public schema GRANT
-- -----------------------------------------------------------------------

-- -----------------------------------------------------------------------
-- 1. 서비스별 Schema 생성
--    shared schema 는 사용 계획이 없으므로 생성하지 않는다.
--    cross-service 공용 데이터가 필요한 경우 별도 마이그레이션으로 추가한다.
-- -----------------------------------------------------------------------
CREATE SCHEMA IF NOT EXISTS auth;
CREATE SCHEMA IF NOT EXISTS user_core;
CREATE SCHEMA IF NOT EXISTS engagement;
CREATE SCHEMA IF NOT EXISTS chat;
CREATE SCHEMA IF NOT EXISTS robot_device;
CREATE SCHEMA IF NOT EXISTS robot_collection;
CREATE SCHEMA IF NOT EXISTS vision;

-- -----------------------------------------------------------------------
-- 2. 서비스별 전용 User 생성 (password = local)
--    role 생성은 GRANT 보다 반드시 먼저 수행해야 한다.
-- -----------------------------------------------------------------------
DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'auth_user') THEN
        CREATE USER auth_user WITH PASSWORD 'local';
    END IF;

    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'user_user') THEN
        CREATE USER user_user WITH PASSWORD 'local';
    END IF;

    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'notification_user') THEN
        CREATE USER notification_user WITH PASSWORD 'local';
    END IF;

    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'engagement_user') THEN
        CREATE USER engagement_user WITH PASSWORD 'local';
    END IF;

    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'chat_media_user') THEN
        CREATE USER chat_media_user WITH PASSWORD 'local';
    END IF;

    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'robot_device_user') THEN
        CREATE USER robot_device_user WITH PASSWORD 'local';
    END IF;

    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'robot_collection_user') THEN
        CREATE USER robot_collection_user WITH PASSWORD 'local';
    END IF;

    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'vision_report_user') THEN
        CREATE USER vision_report_user WITH PASSWORD 'local';
    END IF;
END
$$;

-- -----------------------------------------------------------------------
-- 3. Schema 별 GRANT
--    원칙: 해당 서비스 user 에게만 USAGE + CREATE 부여
--          cross-schema SELECT 는 별도 View/GRANT 로 제한
--    각 서비스 Flyway V001 은 CREATE SCHEMA IF NOT EXISTS 를 포함하므로,
--    fresh local DB 에서 해당 문장이 permission denied 로 실패하지 않도록
--    database-level CREATE 도 로컬 전용으로 부여한다.
-- -----------------------------------------------------------------------

DO $$ BEGIN GRANT CREATE ON DATABASE turtle TO auth_user; EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'GRANT CREATE ON DATABASE turtle TO auth_user 건너뜀: %', SQLERRM; END $$;
DO $$ BEGIN GRANT CREATE ON DATABASE turtle TO user_user; EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'GRANT CREATE ON DATABASE turtle TO user_user 건너뜀: %', SQLERRM; END $$;
DO $$ BEGIN GRANT CREATE ON DATABASE turtle TO engagement_user; EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'GRANT CREATE ON DATABASE turtle TO engagement_user 건너뜀: %', SQLERRM; END $$;
DO $$ BEGIN GRANT CREATE ON DATABASE turtle TO chat_media_user; EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'GRANT CREATE ON DATABASE turtle TO chat_media_user 건너뜀: %', SQLERRM; END $$;
DO $$ BEGIN GRANT CREATE ON DATABASE turtle TO robot_device_user; EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'GRANT CREATE ON DATABASE turtle TO robot_device_user 건너뜀: %', SQLERRM; END $$;
DO $$ BEGIN GRANT CREATE ON DATABASE turtle TO robot_collection_user; EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'GRANT CREATE ON DATABASE turtle TO robot_collection_user 건너뜀: %', SQLERRM; END $$;
DO $$ BEGIN GRANT CREATE ON DATABASE turtle TO vision_report_user; EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'GRANT CREATE ON DATABASE turtle TO vision_report_user 건너뜀: %', SQLERRM; END $$;

-- auth schema → auth_user
GRANT USAGE, CREATE ON SCHEMA auth TO auth_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA auth
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO auth_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA auth
    GRANT USAGE, SELECT ON SEQUENCES TO auth_user;

-- user_core schema
--   user_user: Flyway 마이그레이션 수행자 (USAGE + CREATE)
--   notification_user: user 정보 읽기 전용 (USAGE 만)
--     → ALTER DEFAULT PRIVILEGES 로 user_user 가 생성하는 테이블에
--       SELECT 를 자동 부여하여 GRANT SELECT 를 명시적으로 반복하지 않는다.
GRANT USAGE, CREATE ON SCHEMA user_core TO user_user;
GRANT USAGE ON SCHEMA user_core TO notification_user;
ALTER DEFAULT PRIVILEGES FOR ROLE user_user IN SCHEMA user_core
    GRANT SELECT ON TABLES TO notification_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA user_core
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO user_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA user_core
    GRANT USAGE, SELECT ON SEQUENCES TO user_user;

-- engagement schema → engagement_user
GRANT USAGE, CREATE ON SCHEMA engagement TO engagement_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA engagement
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO engagement_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA engagement
    GRANT USAGE, SELECT ON SEQUENCES TO engagement_user;

-- chat schema → chat_media_user
GRANT USAGE, CREATE ON SCHEMA chat TO chat_media_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA chat
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO chat_media_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA chat
    GRANT USAGE, SELECT ON SEQUENCES TO chat_media_user;

-- robot_device schema → robot_device_user
GRANT USAGE, CREATE ON SCHEMA robot_device TO robot_device_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA robot_device
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO robot_device_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA robot_device
    GRANT USAGE, SELECT ON SEQUENCES TO robot_device_user;

-- robot_collection schema → robot_collection_user
GRANT USAGE, CREATE ON SCHEMA robot_collection TO robot_collection_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA robot_collection
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO robot_collection_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA robot_collection
    GRANT USAGE, SELECT ON SEQUENCES TO robot_collection_user;

-- vision schema → vision_report_user
GRANT USAGE, CREATE ON SCHEMA vision TO vision_report_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA vision
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO vision_report_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA vision
    GRANT USAGE, SELECT ON SEQUENCES TO vision_report_user;

-- -----------------------------------------------------------------------
-- 4. PostGIS 확장 (robot_collection 서비스 공간 데이터 필요)
--    public schema 에 설치하는 것이 PostGIS 표준 관행이다.
--    robot_collection_user 가 존재한 후 GRANT 를 수행한다.
-- -----------------------------------------------------------------------
CREATE EXTENSION IF NOT EXISTS postgis SCHEMA public;
GRANT USAGE ON SCHEMA public TO robot_collection_user;
