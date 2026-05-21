# 통합 테스트 CI 분리 — BE팀 인계 문서

> 2026-05-13 작성, BE팀 리뷰 반영 갱신(#312). GitLab CI(Kubernetes executor) 환경에서 Testcontainers 통합 테스트가 fail하는 문제. **A안(BE @Tag 분리 + 별도 task) BE 합의 완료** — BE 작업 진행 중.

## 1. 문제 배경

### 1.1 인프라 측 진행 사항 (Phase 6 #293 ~ #308)

EchoTurtle 프로젝트의 GitLab CI를 BE의 MSA 폴더 구조에 맞춰 정합한 일련의 작업:

| Release | 이슈 | 내용 |
|---|---|---|
| v0.6.4 | #293 | MSA 폴더 매핑 (`backend/msa/services/`, `backend/msa/infrastructure/`) |
| v0.6.5 | #301 | GitLab Runner Kubernetes executor on k3s (Helm + ArgoCD) |
| v0.6.6 | #302 | gradle wrapper `chmod +x` 권한 fix |
| v0.6.7 | #304 | artifacts 413 fix + gradle cache hostPath 공유 |
| v0.6.8 | #305 | gradle cache slot별 격리 (`$CI_CONCURRENT_ID`) |
| v0.6.9 | #308 | Runner job Pod `memory_limit 1500Mi → 3Gi` (OOMKilled 회피) |

### 1.2 현재 CI 동작 상태

✅ **정상 동작**:
- BE가 `backend/msa/services/*/` 또는 `backend/msa/libs/*/` 변경을 dev에 머지하면 GitLab CI pipeline 자동 trigger
- 9개 서비스(7 services + 2 infrastructure) build job 매핑 정상
- Gradle multi-module 빌드 통과 (의존성 cache hit으로 후속 빌드 약 50% 단축)
- 단위 테스트 통과 (auth-service 기준 53/53 중 51 통과)
- Phase 5 PodOOMKilled alert 실전 동작 (메모리 한계 감지 정확)

⚠️ **Testcontainers 의존 테스트만 fail** (분리 기준은 클래스 명이 아니라 `@Tag` 기준 — BE 리뷰 반영):
- `auth-service`: 전체 53개 중 unit/slice 51개 통과, Testcontainers 2개 fail (`AuthServiceIntegrationTest`, `SecurityConfigDenyAllTest`)
- `user-service`: `UserServiceIntegrationTest` fail (Testcontainers)
- 그 외 서비스의 Testcontainers 의존 테스트도 동일 fail 예상

> **주의**: `SecurityConfigDenyAllTest`처럼 이름은 `*IntegrationTest` 패턴 아니지만 `@Testcontainers` 사용 — 클래스 명 패턴으로 분리 불가. **`@Tag("integration")` 기준 분리만 정확**.

## 2. 문제점 — Testcontainers + Kubernetes Executor

### 2.1 에러 메시지

GitLab CI job 로그:
```
AuthServiceIntegrationTest > initializationError FAILED
    java.lang.IllegalStateException at DockerClientProviderStrategy.java:274

SecurityConfigDenyAllTest > initializationError FAILED
    java.lang.IllegalStateException at DockerClientProviderStrategy.java:229
```

### 2.2 근본 원인

- 우리 GitLab Runner는 **Kubernetes executor** (k3s 안에 Pod로 job 실행)
- 각 job Pod 안에는 docker daemon **없음**
- Testcontainers 라이브러리가 `DockerClientProviderStrategy`로 docker daemon 탐색 → **NotFound**
- 결과적으로 `@Testcontainers` 어노테이션 박힌 모든 통합 테스트 fail

### 2.3 영향 받는 통합 테스트 11개 (전체 목록)

#### auth-service (2개)
| 파일 | 클래스 선언 라인 | 사용 컨테이너 |
|---|---|---|
| `backend/msa/services/auth-service/src/test/java/kr/echoturtle/auth/AuthServiceIntegrationTest.java` | **52** | PostgreSQL |
| `backend/msa/services/auth-service/src/test/java/kr/echoturtle/auth/infrastructure/config/SecurityConfigDenyAllTest.java` | **52** | PostgreSQL |

#### user-service (1개)
| 파일 | 클래스 선언 라인 | 사용 컨테이너 |
|---|---|---|
| `backend/msa/services/user-service/src/test/java/kr/echoturtle/user/UserServiceIntegrationTest.java` | **53** | PostgreSQL |

#### robot-device-service (1개)
| 파일 | 클래스 선언 라인 | 사용 컨테이너 |
|---|---|---|
| `backend/msa/services/robot-device-service/src/test/java/kr/echoturtle/robotdevice/RobotDeviceIntegrationTest.java` | **33** | PostgreSQL (`@DataJpaTest`) |

#### robot-collection-service (1개)
| 파일 | 클래스 선언 라인 | 사용 컨테이너 |
|---|---|---|
| `backend/msa/services/robot-collection-service/src/test/java/kr/echoturtle/robotcollection/CollectionEventIntegrationTest.java` | **58** | PostgreSQL + PostGIS |

#### chat-media-service (1개)
| 파일 | 클래스 선언 라인 | 사용 컨테이너 |
|---|---|---|
| `backend/msa/services/chat-media-service/src/test/java/kr/echoturtle/chatmedia/PhotoIntegrationTest.java` | **52** | PostgreSQL + MongoDB |

#### engagement-service (4개 — Base + 자식 3)
| 파일 | 클래스 선언 라인 | 사용 컨테이너 |
|---|---|---|
| `backend/msa/services/engagement-service/src/test/java/kr/echoturtle/engagement/integration/EngagementIntegrationTestBase.java` | **48** (abstract) | PostgreSQL + Kafka (자식 공유) |
| `backend/msa/services/engagement-service/src/test/java/kr/echoturtle/engagement/integration/ParticipationFlowIntegrationTest.java` | **33** | (base 상속) |
| `backend/msa/services/engagement-service/src/test/java/kr/echoturtle/engagement/integration/RaidLifecycleIntegrationTest.java` | **43** | (base 상속) |
| `backend/msa/services/engagement-service/src/test/java/kr/echoturtle/engagement/integration/TurtleStatsRewardIntegrationTest.java` | **31** | (base 상속) |

#### mqtt-bridge-service (1개 — Testcontainers 미사용)
| 파일 | 클래스 선언 라인 | 사용 컨테이너 |
|---|---|---|
| `backend/msa/services/mqtt-bridge-service/src/test/java/kr/echoturtle/mqttbridge/infrastructure/kafka/MqttBridgeEventConsumerIntegrationTest.java` | **64** | `@EmbeddedKafka` (Testcontainers X) |

> **참고**: `mqtt-bridge-service`는 `@EmbeddedKafka`(JUnit embedded Kafka) 사용으로 docker 의존성 없음 — 현재 CI에서 통과 가능. 단 분리 정책상 동일하게 `@Tag("integration")` 박는 게 일관성.

### 2.4 핵심 발견 — `@Tag("integration")` 마커 부재

**위 11개 클래스 모두 `@Tag` 어노테이션 박혀있지 않음**.

→ CI에서 `gradle test --exclude-tag integration` 같은 분리 명령으로 **걸러낼 수 없음**.

## 3. 해결방안 — 2개 옵션 (BE 리뷰 반영, 옵션 C 제거)

> BE 리뷰 결과 사실상 2개로 정리됨. host docker socket mount(이전 옵션 C)는 보안 위험이 너무 커서 제외.

### Option A — BE `@Tag` + `tasks.test` 분리 + 별도 `integrationTest` task (정합, **합의 완료** ★)

#### 3.A.1 BE팀 작업

11개 통합 테스트 클래스 선언 위에 `@Tag("integration")` 추가:

```java
import org.junit.jupiter.api.Tag;

@SpringBootTest
@Testcontainers
@Tag("integration")          // ← 추가
class AuthServiceIntegrationTest {
    ...
}
```

**적용 위치** (각 클래스 선언 라인 바로 위):

| # | 파일 | 라인 |
|---|---|---|
| 1 | `auth-service/.../AuthServiceIntegrationTest.java` | line **51** (52 선언 위) |
| 2 | `auth-service/.../infrastructure/config/SecurityConfigDenyAllTest.java` | line **51** |
| 3 | `user-service/.../UserServiceIntegrationTest.java` | line **52** |
| 4 | `robot-device-service/.../RobotDeviceIntegrationTest.java` | line **32** |
| 5 | `robot-collection-service/.../CollectionEventIntegrationTest.java` | line **57** |
| 6 | `chat-media-service/.../PhotoIntegrationTest.java` | line **51** |
| 7 | `engagement-service/.../integration/EngagementIntegrationTestBase.java` | line **47** (base에 박으면 자식 3개 상속 — JUnit 5 `@Tag` 상속 동작) |
| 8 | (engagement 3 자식은 base 상속이라 추가 불필요, 다만 명시성 위해 각각 박아도 OK) |
| 9 | `mqtt-bridge-service/.../MqttBridgeEventConsumerIntegrationTest.java` | line **63** |

> JUnit 5 `@Tag`는 abstract class에서 상속됨 — engagement는 base에만 박으면 자식 3개 자동 적용.

#### 3.A.2 BE팀: `build.gradle.kts` toggle 추가 (선택, 더 깔끔)

`backend/msa/build.gradle.kts` 또는 각 서비스 `build.gradle.kts`에 test task 설정:

```kotlin
subprojects {
    tasks.withType<Test>().configureEach {
        useJUnitPlatform {
            // CI에서 -PexcludeIntegration 전달 시 통합 테스트 제외
            if (project.hasProperty("excludeIntegration")) {
                excludeTags("integration")
            }
        }
    }
}
```

**BE 리뷰 권장 — 별도 task 분리 패턴** (이 패턴으로 진행):

```kotlin
val integrationTest = tasks.register<Test>("integrationTest") {
    useJUnitPlatform { includeTags("integration") }
    shouldRunAfter("test")
}

tasks.test {
    useJUnitPlatform { excludeTags("integration") }
}
```

→ CI는 `gradle test`만 호출하면 자동 단위 테스트만 실행. `gradle integrationTest`는 별도 task로 manual/nightly 실행 가능.

**장점**:
- 명확한 task 분리 — `test` vs `integrationTest` 의도 명시
- CI 변경 최소 (`.spring-test`는 그대로 — 자동 단위만)
- 별도 manual integration job 추가 시 `:integrationTest` task 직접 호출 가능

#### 3.A.3 인프라 측 작업 (BE의 별도 task 분리 패턴 기준)

기존 `.spring-test`는 **변경 없음** — BE가 `tasks.test`에 `excludeTags("integration")` 박으면 `gradle test`는 자동 단위만 실행.

**신규 `.spring-integration-test` template 추가** (이미 #312에서 사전 박음):
```yaml
.spring-integration-test:
  stage: test
  image: gradle:8-jdk21
  variables:
    GRADLE_USER_HOME: /cache/gradle/$CI_CONCURRENT_ID
  script:
    - cd backend/msa
    - chmod +x ./gradlew
    - ./gradlew :$GRADLE_MODULE:integrationTest
  when: manual           # ← 자동 trigger X, 수동 실행
  allow_failure: true    # ← Docker daemon 없을 때 fail해도 pipeline 통과
```

→ BE가 `integrationTest` task 박으면 manual trigger로 즉시 활성화 가능. Phase 7에 정합 Docker runner 준비되면 `when: manual` 제거.

### Option B — Kubernetes runner privileged DinD enable (Phase 7+ 검토 대상)

각 CI job Pod에 `docker:24-dind` service container 사이드카로 띄움. Phase 7 시점에 정합 Docker-capable runner 준비 후 mandatory gate로 전환 검토.

**구성**:
```toml
# values.yaml — runners.kubernetes 안
[[runners.kubernetes.services]]
  name = "docker:24-dind"
  alias = "docker"
  command = ["--tls=false"]
```

```yaml
# .gitlab-ci.yml — integration test 전용 variables
variables:
  DOCKER_HOST: tcp://docker:2375
  TESTCONTAINERS_HOST_OVERRIDE: docker
```

**비용·위험**:
- 메모리: 각 job + 1-2GB (Node-A 부담 Phase 7 진입 시 더 빠듯)
- privileged 권한 필요 — 보안 검토 (`infra/docs/CNI-NETWORKPOLICY.md` 정책과 합의 필요)
- runner 속도 ↓ (dind 띄우는 시간 + cleanup)

**전환 조건**:
- BE의 통합 테스트 안정화 (현재 Testcontainers 사용 패턴 검증)
- Node-A 자원 여유 확보 또는 별도 EC2 runner 분리
- 보안 review 통과

## 4. 합의 결과 — Option A (CI gate 명시)

BE 리뷰(2026-05-13) 결과:

> **CI 기본 gate = unit/slice 통과 mandatory**  
> **integration gate = Docker-capable runner 준비 후 mandatory 전환** (현 시점 manual/allow_failure)

### 4.1 작업 부담 분배
| 작업 | 담당 | 분량 |
|---|---|---|
| 11개 클래스에 `@Tag("integration")` (engagement base 포함) | **BE팀** | 30분-1시간 |
| `tasks.test` excludeTags + 별도 `integrationTest` task 분리 | **BE팀** | 30분 |
| `.spring-integration-test` template 사전 추가 (manual + allow_failure) | **인프라 #312** | 완료 |
| 검증 (manual pipeline trigger) | 인프라 + BE | 10분 |

### 4.2 진행 순서
1. **인프라 #312**: doc 갱신(본 문서) + `.spring-integration-test` template 사전 추가 — **완료**
2. **BE팀**: 11개 클래스 `@Tag` + `build.gradle.kts` `tasks.test` exclude + `integrationTest` task — 진행 중
3. **검증**: BE 머지 후 새 pipeline trigger
   - 기본 `.spring-test`: 단위만 통과 (자동 trigger)
   - 신규 `.spring-integration-test`: manual trigger 시 통합 실행 (`allow_failure: true`이라 fail해도 pipeline 통과)
4. **Phase 7 시점**: Docker runner 준비 + integration gate mandatory 전환 (Option B)

## 5. 보충 정보

### 5.1 BE 입장에서 통합 테스트 실행 방법 (Option A 이후)

```bash
# 로컬 — 단위 + 통합 모두
cd backend/msa
./gradlew :services:auth-service:test                 # 단위만 (Tag exclude)
./gradlew :services:auth-service:integrationTest      # 통합만 (별도 task)

# 또는 IDE에서 통합 테스트 클래스 직접 실행
```

### 5.2 통합 테스트 별도 환경 후보 (장기)

- 로컬: `docker-compose.local.yml` 띄우고 IDE에서 실행
- 또는 BE팀 노트북에 Testcontainers reuse 활성 (`testcontainers.reuse.enable=true` properties)
- 또는 인프라 측에서 별도 EC2 또는 dind Pod 따로 운영 (Phase 7+ 검토)

### 5.3 인프라 측 자료
- `infra/docs/CICD.md` — CI/CD 전체 구성
- `infra/docs/CNI-NETWORKPOLICY.md` — k8s 보안 정책 (host docker socket 권한 관련)
- `infra/k8s/infra/gitlab-runner/values.yaml` — Runner Helm values
- `.gitlab-ci.yml` — CI pipeline 정의

---

## 6. 결정 완료 (BE 리뷰 2026-05-13)

- [x] **Option A**: `@Tag("integration")` + `tasks.test` excludeTags + 별도 `integrationTest` task ✅
- [ ] Option B: Phase 7+ 검토 (DinD-capable runner 준비 후)

### CI gate 정의
| Gate | 대상 | 트리거 | 결과 |
|---|---|---|---|
| **CI 기본** (mandatory) | unit/slice 테스트 | dev/release 머지 시 자동 | fail 시 pipeline fail |
| **Integration** (현재 advisory) | Testcontainers 의존 | `.spring-integration-test` manual | `allow_failure: true` — 인프라 미준비 |
| **Integration** (미래 mandatory) | Testcontainers 의존 | 자동 | fail 시 pipeline fail (Phase 7+, DinD 준비 후) |

### 인프라 #312 작업 완료 항목
- 본 doc 갱신 (BE 리뷰 4가지 반영)
- `.gitlab-ci.yml`에 `.spring-integration-test` template 사전 추가 (`when: manual` + `allow_failure: true`)
- BE 측 `integrationTest` task 머지 후 별도 작업 없이 manual trigger로 활성화 가능
