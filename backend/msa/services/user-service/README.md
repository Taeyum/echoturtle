# user-service

MSA user-service — User 도메인 + Notification 모듈 통합 서비스.

## 기술 스택

- Java 21 / Spring Boot 3.5.13
- PostgreSQL (schema: user_core)
- Flyway V001 — users / user_oauth_links / notifications / notification_preferences / outbox_events
- Kafka (Outbox 패턴)
- Spring Cloud Eureka Client (local profile)

## 빌드 및 실행

```bash
# 빌드
cd backend/msa
./gradlew :services:user-service:build

# 로컬 실행 (local profile)
./gradlew :services:user-service:bootRun
```

## local profile Eureka 검증

- [ ] http://localhost:8761 에 `user-service` 인스턴스 등록됨
- [ ] Gateway 경유 `/api/v1/users/**` 200 OK
- [ ] Gateway 경유 `/api/v1/notifications/**` 200 OK
- [ ] `/internal/users/guest/by-guest-id/{guestId}` Gateway → user-service 라우팅 확인

## 엔드포인트 목록

### Public API (Gateway 경유)

| Method | Path | 설명 |
|--------|------|------|
| GET | /api/v1/users/me | 내 정보 조회 |
| PATCH | /api/v1/users/me/nickname | 닉네임 변경 |
| GET | /api/v1/users/me/oauth-links | OAuth 연결 목록 |
| GET | /api/v1/users | 전체 사용자 (ADMIN) |
| GET | /api/v1/notifications | 알림 수신함 |
| GET | /api/v1/notifications/unread-count | 읽지 않은 수 |
| PATCH | /api/v1/notifications/{id}/read | 단건 읽음 처리 |
| PATCH | /api/v1/notifications/read-all | 전체 읽음 처리 |
| GET | /api/v1/notifications/preferences | 알림 수신 설정 조회 |
| PUT | /api/v1/notifications/preferences | 알림 수신 설정 변경 |

### Internal API (Gateway 전용)

| Method | Path | 설명 |
|--------|------|------|
| POST | /internal/users/guest | 게스트 사용자 생성 |
| POST | /internal/users/promote | 사용자 승격 (소셜 로그인 완료) |
| GET | /internal/users/guest/by-guest-id/{guestId} | 게스트 컨텍스트 조회 (canonical) |
| GET | /internal/users/guest-context?guestId={uuid} | 게스트 컨텍스트 조회 (deprecated, since 2026-05-10 — 제거 예정) |

## Cutover Readiness

| 항목 | 결정 |
|------|------|
| writeMode | `freeze_then_cutover` |
| dual_write | ADR 미승인 — 비활성화 |
| shadow read | monolithic-app과 병행 기간(7~14일) 동안 응답 비교 |
| canary 진행 기준 | 1% → 5xx < 0.1% + p95 < 200ms → 10% → 100% |
| rollback | Gateway route를 monolithic-app으로 원복 (1분 이내) |
| data parity query | `SELECT COUNT(*) FROM user_core.users` vs `users` 테이블 비교 |
| p95/5xx baseline | p95 < 200ms, 5xx < 0.1% |
| 병행 운영 조건 | 7~14일간 monolithic-app 병행 운영 후 완전 전환 |

## 아키텍처 제약 (ArchUnit)

- Rule 1: api → application → domain ← infrastructure 계층 의존성
- Rule 2: `user.domain` ↔ `notification.domain` 직접 의존 금지 (port만 허용)
- Rule 5: Kafka self-consume 금지
- Rule 6: @KafkaListener는 ce_source 헤더 검증 필수
