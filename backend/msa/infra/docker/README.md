# MSA 로컬 인프라 (docker-compose.local.yml)

위치: `backend/msa/infra/docker/`

로컬 개발 환경 전용 부트스트랩 Compose 파일입니다.
운영(k3s/Helm) 환경은 레포 루트 `/infra/k8s/` Infra 팀 담당이며 본 Compose 와 무관합니다.

---

## 기동

```bash
cd backend/msa/infra/docker

# (최초 1회) 포트·자격증명 환경 변수 파일 준비
cp .env.example .env
# .env 를 편집하여 monolith 포트 충돌 시 값 조정

docker compose -f docker-compose.local.yml up -d
```

---

## 서비스 포트

host 포트는 `.env` 의 환경 변수로 재정의할 수 있습니다.

| service  | 환경 변수                  | 기본값        | container 내부 포트 | 비고                                      |
|----------|---------------------------|--------------|--------------------|--------------------------------------------|
| postgres | `MSA_POSTGRES_PORT`       | **15432**    | 5432               | PostGIS 포함. monolith(5432) 우회          |
| mongo    | `MSA_MONGO_PORT`          | **27018**    | 27017              | monolith(27017) 우회                       |
| redis    | `MSA_REDIS_PORT`          | **16379**    | 6379               | monolith(6379) 우회                        |
| kafka    | `MSA_KAFKA_PORT`          | **9092**     | 9092               | host → container(29092) dual listener      |
| emqx     | `MSA_MQTT_PORT`           | **1884**     | 1883               | MQTT. monolith(1883) 우회                  |
|          | `MSA_EMQX_DASHBOARD_PORT` | **18083**    | 18083              | Dashboard (admin/public) — 보안 주의 참조  |
| minio    | `MSA_MINIO_API_PORT`      | **9100**     | 9000               | S3 API. monolith(9000) 우회               |
|          | `MSA_MINIO_CONSOLE_PORT`  | **9101**     | 9001               | Console. monolith(9001) 우회              |

> **보안 주의**: EMQX 기본 dashboard 계정(admin/public) 은 로컬 전용이다. 외부 노출 환경에서는 18083 port 차단 또는 계정 변경 필수.
> **MQTT auth/ACL**: 현재 anonymous allow 상태(로컬 개발 편의). robot client / bridge user 분리 ACL 은 mqtt-bridge MR 에서 설정 예정.

---

## monolith 와 동시 실행 포트 충돌 회피

| 서비스      | monolith 기본 | MSA 기본  |
|------------|--------------|-----------|
| PostgreSQL | 5432         | 15432     |
| MongoDB    | 27017        | 27018     |
| Redis      | 6379         | 16379     |
| MQTT       | 1883         | 1884      |
| MinIO API  | 9000         | 9100      |
| MinIO UI   | 9001         | 9101      |

Kafka(9092) · EMQX Dashboard(18083) 는 monolith 와 겹치지 않아 기본값 유지.

---

## Kafka 접속 가이드

Kafka 는 dual listener 를 제공합니다. 실행 환경에 맞는 bootstrap-servers 를 사용합니다.

| 실행 환경                          | bootstrap-servers                      |
|----------------------------------|----------------------------------------|
| Docker Compose 내부 (container)   | `kafka:29092`                          |
| host IDE (IntelliJ 등)            | `localhost:${MSA_KAFKA_PORT:-9092}`    |

```yaml
# application-local.yml 예시 (host IDE 실행)
spring:
  kafka:
    bootstrap-servers: localhost:9092

# application-compose.yml 예시 (container 내 실행)
spring:
  kafka:
    bootstrap-servers: kafka:29092
```

---

## Healthcheck 확인

```bash
docker compose -f docker-compose.local.yml ps
```

모든 서비스가 `healthy` 상태인지 확인합니다.

---

## PostgreSQL 초기화 검증

컨테이너 기동 후 아래 SQL 로 schema / user / GRANT / PostGIS 를 확인합니다.

```sql
-- 접속: psql -h localhost -p 15432 -U turtle_admin -d turtle

-- 1. schema 목록 (7개 기대)
SELECT schema_name
FROM information_schema.schemata
WHERE schema_name NOT IN ('pg_catalog', 'information_schema', 'pg_toast', 'public')
ORDER BY schema_name;
-- 예상 결과: auth, chat, engagement, robot_collection, robot_device, user_core, vision

-- 2. user 목록 (8개 기대)
SELECT rolname
FROM pg_catalog.pg_roles
WHERE rolname IN (
    'auth_user', 'user_user', 'notification_user',
    'engagement_user', 'chat_media_user',
    'robot_device_user', 'robot_collection_user', 'vision_report_user'
)
ORDER BY rolname;

-- 3. schema 권한 확인 (예시: auth_user → auth schema)
SELECT has_schema_privilege('auth_user', 'auth', 'USAGE');   -- true
SELECT has_schema_privilege('auth_user', 'auth', 'CREATE');  -- true

-- 4. PostGIS 버전 확인
SELECT PostGIS_full_version();
```

---

## 종료 및 볼륨 정리

```bash
# 컨테이너만 종료 (볼륨 유지)
docker compose -f docker-compose.local.yml down

# 컨테이너 + 볼륨 완전 제거 (데이터 초기화)
docker compose -f docker-compose.local.yml down -v
```

---

## 운영 환경 핸드오프

- prod / staging 환경(k3s/Helm) 설정은 레포 루트 `/infra/k8s/` 에서 Infra 팀이 관리합니다.
- 본 `docker-compose.local.yml` 은 로컬 개발 부트스트랩 전용이며 운영에 적용하지 않습니다.
- 서비스별 접속 정보(password 등) 는 운영 시 Kubernetes Secret / Vault 로 관리합니다.
