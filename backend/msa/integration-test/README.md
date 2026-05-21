# MSA Integration Test HTTP Scenario

이 디렉터리는 MSA migration Phase 1 에서 Gateway 경유 수동 E2E smoke 를 실행하기 위한 IntelliJ HTTP Client 시나리오를 보관한다.

## 범위

- `http/e2e-msa.http` 는 Gateway 경유 MSA 골든 시나리오 + missing parameter negative 를 다룬다.
- 동시 삭제, projection lag, scheduler retry 같은 edge case 는 service 별 integration test 로 위임한다.
- monolithic-app 응답 정합 비교 / visibility matrix 검증 / GuestPrincipal 시나리오는 별 MR (이슈 #316 후속) 로 분리한다.
- 실 1회 실행 결과 보고서는 별도 issue 산출물 영역으로 분리한다 (본 디렉터리는 시나리오 정의 한정).

## 실행 전제

1. local infra 가 실행 중이어야 한다.
   - PostgreSQL, Redis, MongoDB, Kafka, MinIO
2. MSA 서비스 8 개가 `local` profile 로 실행 중이어야 한다.
   - discovery-server (8761), gateway-service (8080)
   - auth-service (8081), user-service (8082)
   - robot-device-service (8085), engagement-service (8087)
   - chat-media-service (8088), robot-collection-service (8089)
3. local 한정 test-fixture 두 가지가 활성화되어야 한다.
   - auth-service `application-local.yml` 의 `auth.test-fixture.enabled: true` (Phase A login fixture)
   - robot-collection-service `application-local.yml` 의 `robot-collection.test-fixture.enabled: true` (Phase C publish helper)
4. Phase B verify 는 active QR token hash fixture 가 필요하다.
5. Phase D 는 trash-summary endpoint 가 `200 OK` 와 `items` 배열 형식의 응답을 반환하는지까지만 검증한다 (shape smoke). 1회 호출에서 `items=[]` 도 허용한다 — Phase C publish → engagement consumer projection 반영 사이의 비동기 lag 가 IntelliJ HTTP Client 의 polling/retry 미지원으로 .http 단독 자동화 범위를 벗어나기 때문이다. `PLASTIC count >= 1` 의 projection 종단 정합 검증은 별 MR (httpyac / script 기반 retry harness) 로 분리한다.

## 실행 순서

1. Phase A 에서 test-fixture login 으로 HOST / PARTICIPANT / OUTSIDER 의 `AUTH_SESSION` cookie 를 확보한다.
   - auth-service `POST /internal/test-fixture/auth/login` 직접 호출 (`@authHost`, Gateway routes 외부 path 라 8081 직통)
2. Phase B 에서 Gateway 경유 official raid 를 생성하고 participant 를 신청/인증한다.
3. Phase C 에서 robot-collection-service publish-helper 로 `turtle.collection.recorded.v1` 이벤트를 발행한다.
   - `POST /internal/test-fixture/collections/publish-recorded` 직접 호출 (`@rcollHost`, 8089 직통)
4. Phase D 에서 MSA trash-summary 응답을 확인한다.
5. Phase E 에서 photo presign + PUT direct upload (MinIO) + confirm 을 검증한다.
6. Phase F 에서 trash-photos missing trashType negative case 를 검증한다.
7. notification (lifecycle / 보상) 시나리오는 본 .http 의 scope 외 — `NotificationType` enum 의 RAID 보상 종류 부재 + engagement publisher / user-service consumer 사이의 `ce_type` prefix mismatch 두 선결 결함을 별 MR 로 분리한다 (이슈 #316 후속).

## 실패 triage

| 증상 | 우선 확인 |
|------|-----------|
| Phase A 404 | auth-service 의 `auth.test-fixture.enabled` flag + `@Profile("local")` 활성 여부 |
| `AUTH_SESSION` 없음 | Set-Cookie 가 내려오지 않은 것이므로 이후 Phase 를 실행하지 않는다 |
| Phase B verify 400 | `qrTokenHash` fixture 가 active 상태인지 확인 |
| Phase C 404 | robot-collection-service 의 `robot-collection.test-fixture.enabled` flag |
| Phase D `items` 배열 아님 / 200 외 status | shape smoke 가 깨진 경우만 실패로 본다. `items=[]` 자체는 publish → projection lag 로 인한 정상 허용 케이스. PLASTIC count 검증은 본 시나리오 scope 외 |
| Phase E presigned PUT 실패 | MinIO 가 9100 포트 listening 인지, `chat-media.s3.bucket` 가 존재하는지 |
| Phase F 400 외 | missing trashType negative case 만 다루므로 401 류는 본 시나리오 범위 외 |

## 로컬 파일

- `fixtures/` 는 로컬 binary fixture 전용이며 commit 하지 않는다 (Phase E-2 PUT 대상).
- `.env`, `.env.*` 는 로컬 override 전용이며 commit 하지 않는다.
- `.env.example`, `.env.local.example`, `.env.ci.example` 같은 example 파일은 commit 할 수 있다.
