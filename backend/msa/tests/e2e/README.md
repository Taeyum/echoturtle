# MSA E2E 테스트 모듈 (`tests/e2e`)

Gateway(http://localhost:8080) 경유 E2E 시나리오를 실행하기 위한 격리 Gradle 서브프로젝트.
9개 서비스 의존성을 classpath 에 포함하지 않으며, 외부에서 서비스를 직접 기동한 후 HTTP 로 검증한다.

## 모듈 구조

```
tests/e2e/
└── src/test/java/kr/echoturtle/e2e/
    ├── bootstrap/   E2EBootstrapContextLoadTest — 객체 생성 smoke (외부 기동 불필요)
    ├── client/      E2EClient — Gateway 경유 HTTP wrapper (RestClient 기반)
    ├── config/      E2EConfig — 환경 변수 + default 값 단일 진입점
    ├── fixture/     FixtureLoader (actor JWT), RaidTestFixture (engagement DB 직접 INSERT)
    ├── query/       OutboxQuery (engagement DB), NotificationQuery (user_core DB)
    └── trigger/     SchedulerTrigger (engagement-service 스케줄러 강제 실행)
```

## 실행 전제

### 1. 로컬 인프라 기동

```bash
docker-compose -f backend/msa/infra/docker/docker-compose.local.yml up -d
# PostgreSQL(15432), Redis(16379), MongoDB(27018), Kafka(9092), MinIO(9100) 5종
```

### 2. MSA 9 서비스 bootRun (`local` profile)

| 서비스 | 포트 | 비고 |
|--------|------|------|
| discovery-server | 8761 | Eureka |
| gateway-service  | 8080 | Spring Cloud Gateway |
| auth-service     | 8081 | test-fixture 활성 필요 |
| user-service     | 8082 | |
| robot-device-service | 8085 | |
| engagement-service   | 8087 | |
| chat-media-service   | 8088 | |
| robot-collection-service | 8089 | test-fixture 활성 필요 |
| mqtt-bridge-service  | 8086 | |

각 서비스는 `local` profile 로 기동한다:

```bash
cd backend/msa
./gradlew :services:auth-service:bootRun --args='--spring.profiles.active=local'
# ... (각 서비스 동일 패턴)
```

### 3. test-fixture 활성화

auth-service `application-local.yml`:

```yaml
auth:
  test-fixture:
    enabled: true
```

robot-collection-service `application-local.yml`:

```yaml
robot-collection:
  test-fixture:
    enabled: true
```

## E2E 모듈 실행

```bash
cd backend/msa

# bootstrap smoke 단독 — 9 서비스 기동 불필요
./gradlew :tests:e2e:test --console=plain

# E2E 시나리오 전체 (후속 Issue 구현 후) — 9 서비스 기동 필요
./gradlew :tests:e2e:test --console=plain -Pe2e=true
# 또는
./gradlew :tests:e2e:test --console=plain -De2e.enabled=true
```

## 환경 변수 & default 값 (`E2EConfig`)

모든 helper(E2EClient / FixtureLoader / RaidTestFixture / OutboxQuery / NotificationQuery / SchedulerTrigger)는
`E2EConfig` 정적 getter 를 통해 설정 값에 접근한다. Spring ApplicationContext 가 없으므로 `application-e2e.yml` 은 사용하지 않는다.

### 서비스 URL

| 환경 변수 | 기본값 | 설명 |
|-----------|--------|------|
| `E2E_GATEWAY_URL` | `http://localhost:8080` | Gateway base URL |
| `E2E_AUTH_SERVICE_URL` | `http://localhost:8081` | auth-service base URL (fixture 전용) |
| `E2E_ENGAGEMENT_SERVICE_URL` | `http://localhost:8087` | engagement-service base URL |
| `E2E_CHAT_MEDIA_SERVICE_URL` | `http://localhost:8088` | chat-media-service base URL |
| `E2E_RCOLL_SERVICE_URL` | `http://localhost:8089` | robot-collection-service base URL |

### DB 접속 정보

docker-compose.local.yml 의 PostgreSQL 는 MSA_POSTGRES_PORT(기본 **15432**) 로 외부 노출되며, DB 명은 `turtle` 이다.
schema-per-service 구조이며, 서비스별 전용 user 는 `pg-init/00-init.sql` 에서 생성된다.

#### engagement DB (RaidTestFixture, OutboxQuery 사용)

| 환경 변수 | 기본값 | 설명 |
|-----------|--------|------|
| `E2E_ENGAGEMENT_DB_URL` | `jdbc:postgresql://localhost:15432/turtle?currentSchema=engagement` | engagement schema JDBC URL |
| `E2E_ENGAGEMENT_DB_USERNAME` | `engagement_user` | engagement schema 전용 user (password=local) |
| `E2E_ENGAGEMENT_DB_PASSWORD` | `local` | engagement_user password |

#### user_core DB (NotificationQuery 사용)

| 환경 변수 | 기본값 | 설명 |
|-----------|--------|------|
| `E2E_USER_CORE_DB_URL` | `jdbc:postgresql://localhost:15432/turtle?currentSchema=user_core` | user_core schema JDBC URL |
| `E2E_USER_CORE_DB_USERNAME` | `user_user` | user_core schema 전용 user (password=local) |
| `E2E_USER_CORE_DB_PASSWORD` | `local` | user_user password |

> **주의**: `NotificationQuery` 는 `user_core.notifications` 를 조회하므로 engagement JdbcTemplate 을 재사용하면 schema 불일치로 조회 실패한다. 반드시 `E2EConfig.userCoreDbUrl()` 로 별도 DataSource 를 생성해야 한다.

## actor 역할 정의

| actorKey | UUID | role | 시나리오 용도 |
|----------|------|------|---------------|
| `admin` | `00000000-...0001` | HOST | 공식 레이드 생성, 관리자 조회 |
| `participant` | `00000000-...0002` | PARTICIPANT | 레이드 참여, 사진 업로드 |
| `outsider` | `00000000-...0003` | OUTSIDER | 비참여자 조회 검증 |
| `guest` | `00000000-...0004` | OUTSIDER | 인증 O / 레이드 참여 X (완전 익명은 E2EClient.logout() 후 cookie 미보유 흐름) |

> auth-service `TestFixtureLoginRequest` 허용 role: `HOST|PARTICIPANT|OUTSIDER`. `USER` 는 허용되지 않는다.

## 후속 Issue 예정 기능

- `Mr227PhotoDeleteFlowTest` — 사진 삭제 종단 검증 시나리오
- `Mr227ScheduledAutoCancelTest` — 스케줄러 만료 레이드 자동 취소 검증
- `SchedulerTrigger` — engagement-service 에 `/internal/test-fixture/scheduler/trigger-cancel-expired` endpoint 신설 선결 필요

## 기존 .http 시나리오와의 관계

`backend/msa/integration-test/http/e2e-msa.http` 는 IntelliJ HTTP Client 로 실행하는 수동 smoke 시나리오다.
본 모듈은 JUnit 5 기반 자동화 시나리오를 제공하며, `.http` 시나리오와 동일한 Phase 구조를 따른다.

## 주의 사항

- `fixtures/` 디렉터리는 binary fixture 전용이며 commit 하지 않는다.
- `.env`, `.env.*` 는 로컬 override 전용이며 commit 하지 않는다.
- 이 모듈의 테스트는 `@Tag("e2e-bootstrap")` (smoke) 또는 `@Tag("e2e")` (실 시나리오) 로 분류된다.
- SchedulerTrigger 의 `trigger-cancel-expired` endpoint 는 현재 미구현 상태다.
  후속 Issue 에서 engagement-service 에 test-fixture endpoint 가 신설된 후 사용 가능하다.
