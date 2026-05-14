# engagement-service

## 서비스 소개

레이드 게이미피케이션 코어 (Raid / Participation / QR / TurtleStats / Badge / RaidRecord) 와 raid 별 쓰레기 종류 집계 projection 을 단독 소유하는 MSA 서비스다. `engagement` PostgreSQL 스키마를 소유한다.

주요 책임:

- 레이드 생성/수정/삭제/시작/완료 lifecycle
- 참여 신청 / QR 검증 / 자동 완료
- 거북이 스탯 (점수 / 랭킹) + 뱃지 수여
- 레이드 종료 후 record-detail 조회 (`/api/v1/raid-records/official/{raidId}`, `/citizen/{raidId}`)
- `RaidPhotoPermissionPort` projection + chat-media internal HTTP fallback (사진 권한 결정)
- raid 별 쓰레기 종류 집계 projection (`turtle.collection.recorded.v1` consumer + GET `/api/v1/raids/{raidId}/trash-summary`)

### 데이터 저장소

| 저장소 | 위치 | 용도 |
|---|---|---|
| **PostgreSQL** | schema `engagement` | Raid / Participation / TurtleStats / Badge / RaidTrashSummary 본체 + outbox / processed_events |
| **Redis** | DB 0 | QR token TTL 캐시 (10초) |

### 의존 서비스

- **user-service** — 참여자 / HOST role 검증 (internal HMAC)
- **robot-collection-service** — `turtle.collection.recorded.v1` consumer (raid_trash_summary projection)
- **chat-media-service** — `RaidPhotoPermissionPort` projection (`turtle.photo.confirmed.v1` consumer) + HTTP fallback (`/internal/photo-permission`)
- **notification module** — 보상 / 종료 알림 발행 (user-service notification module 로 publish)

---

## Local Profile 검증 (Eureka + Gateway)

local profile 기동 후 다음 절차로 service discovery / Gateway routing 정합성을 검증한다.

### 사전 조건

1. `docker compose up -d` 로 인프라 기동 (PostgreSQL / Kafka / Redis / Eureka)
2. discovery-server bootRun (port 8761)
3. gateway-service bootRun (port 8080)
4. engagement-service bootRun (port 8087, profile=local)

### 검증 체크리스트

- [ ] http://localhost:8761 Eureka dashboard 에 `ENGAGEMENT-SERVICE` instance 가 `UP` 상태로 등록됨
- [ ] `GET http://localhost:8080/actuator/gateway/routes` 응답에 `/api/v1/raids/**`, `/api/v1/raid-records/**`, `/api/v1/participations/**`, `/api/v1/badges/**`, `/api/v1/turtle-stats/**` 라우트가 `engagement-service` 로 매핑되어 있음
- [ ] `GET http://localhost:8080/api/v1/raids/{raidId}/trash-summary` 가 200 OK + JSON body 반환 (Gateway 경유)
- [ ] `http/engagement-service-smoke.http` 시나리오 전체가 1~6 그룹 모두 통과 (Gateway / direct / monolith 비교)

### Prod Profile 검증 (DNS contract)

prod 환경에서는 Eureka 의존 없이 K8s Service DNS endpoint contract 를 사용한다.

- [ ] `application.yml` 의 prod profile section (`spring.config.activate.on-profile: prod`) 의 `eureka.client.enabled = false` 가 적용됨
- [ ] datasource / kafka / redis / S3 / internal-auth secret 환경 변수 누락 시 application 이 `fail-fast` 로 종료
- [ ] readiness/liveness/startup probe path 가 Infra handoff 문서와 일치 (`/actuator/health/{readiness,liveness}`, startup `/actuator/health`)
- [ ] internal HMAC secret 이 K8s Secret 으로 마운트되고 application properties 로 read

상세 cutover 절차는 [runbook.md](./runbook.md) 참조.
