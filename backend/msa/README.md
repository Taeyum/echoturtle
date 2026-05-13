# MSA Backend — 빌드 및 테스트 가이드

> 15 개 Gradle 모듈 — 7 개 도메인 서비스 (`auth-service`, `user-service`, `robot-device-service`, `robot-collection-service`, `chat-media-service`, `engagement-service`, `mqtt-bridge-service`) + 2 개 인프라 모듈 (`infrastructure/discovery-server`, `infrastructure/gateway-service`) + 6 개 공용 라이브러리 (`libs/common-domain`, `libs/common-web`, `libs/common-security`, `libs/common-infra`, `libs/common-event`, `libs/common-archunit-rules`) — 의 빌드 가이드. 단위/슬라이스 테스트와 Testcontainers 의존 통합 테스트를 `@Tag("integration")` + 별도 Gradle task 로 분리하여 GitLab Runner Kubernetes executor (docker daemon 부재) 에서도 push CI 가 안정화되도록 구성한다.

## 빌드 명령

루트는 `backend/msa` (`./gradlew` / `gradlew.bat` 가용). Java 21 toolchain, Spring Boot 3.5.13.

```bash
cd backend/msa

# 전체 빌드 (단위/슬라이스 테스트 포함, 통합 테스트 제외)
./gradlew build

# 특정 서비스만 빌드
./gradlew :services:auth-service:build
```

## 테스트 명령

| Gradle task | 실행 대상 | Docker daemon | 권장 사용처 |
|---|---|---|---|
| `:test` | `@Tag("integration")` **제외** 모든 테스트 (단위 + 슬라이스) | 불필요 | push CI 파이프라인, 로컬 빠른 검증 |
| `:integrationTest` | `@Tag("integration")` 부착 테스트만 (Testcontainers + EmbeddedKafka) | **필수** | 로컬 통합 검증, nightly 파이프라인, 머지 직전 |
| `:test :integrationTest` | 단위 → 통합 순서 (`mustRunAfter` 로 강제) | 통합 단계에서 필수 | 머지 전 풀 검증 |

### 단위/슬라이스만 (Docker 불필요)

```bash
# 전 서비스 일괄
./gradlew test

# 특정 서비스
./gradlew :services:auth-service:test
```

`build.gradle.kts` 의 `tasks.named<Test>("test") { useJUnitPlatform { excludeTags("integration") } }` 적용으로 `@Tag("integration")` 부착 클래스는 자동 제외된다.

### 통합 테스트만 (Docker 필수)

```bash
# 전 서비스 일괄
./gradlew integrationTest

# 특정 서비스
./gradlew :services:auth-service:integrationTest
./gradlew :services:engagement-service:integrationTest
```

`tasks.register<Test>("integrationTest") { useJUnitPlatform { includeTags("integration") } }` 로 `@Tag("integration")` 부착 클래스만 선택 실행. Testcontainers 가 PostgreSQL / Kafka 컨테이너를 자동 기동하므로 로컬에 Docker Desktop 또는 Docker daemon 이 가동 중이어야 한다.

### 단위 → 통합 순서 실행

```bash
./gradlew test integrationTest
```

`integrationTest.mustRunAfter(tasks.named("test"))` 로 hard ordering 강제. 두 task 가 동시 실행 요청되어도 단위 → 통합 순서가 보장된다.

## 통합 테스트 클래스 식별

다음 13 개 클래스가 현재 `@Tag("integration")` 으로 분리되어 있다 (Testcontainers PostgreSQL / Kafka / EmbeddedKafka 의존).

| 서비스 | 클래스 (경로 prefix: `services/{service}/src/test/java/...`) | 의존 인프라 |
|---|---|---|
| auth-service | `AuthServiceIntegrationTest`, `SecurityConfigDenyAllTest` | Testcontainers PostgreSQL |
| user-service | `UserServiceIntegrationTest` | Testcontainers PostgreSQL |
| robot-device-service | `RobotDeviceIntegrationTest` | Testcontainers PostgreSQL |
| robot-collection-service | `CollectionEventIntegrationTest` | Testcontainers PostgreSQL |
| chat-media-service | `PhotoIntegrationTest` | Testcontainers PostgreSQL |
| engagement-service | `EngagementIntegrationTestBase` (abstract base) + 자식 5 (`ParticipationFlowIntegrationTest`, `RaidLifecycleIntegrationTest`, `RaidTrashSummaryFlowTest`, `RaidTrashSummaryKafkaConsumerIT`, `TurtleStatsRewardIntegrationTest`) | Testcontainers PostgreSQL + Kafka |
| mqtt-bridge-service | `MqttBridgeEventConsumerIntegrationTest` | EmbeddedKafka (Docker 불필요하지만 분류 일관성 위해 동일 `@Tag` 부착) |

### 신규 통합 테스트 추가 시

1. 클래스 선언 위에 `@Tag("integration")` 부착
2. `import org.junit.jupiter.api.Tag;` 추가
3. JUnit 5 `@Tag` 는 abstract base 에서 상속되지만, grep 가독성을 위해 자식 클래스에도 명시 부착 권장
4. 본 README 의 "통합 테스트 클래스 식별" 표에 한 줄 추가

```java
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
@Tag("integration")
class NewFlowIntegrationTest {
    // ...
}
```

## IDE Run Configuration

IntelliJ IDEA / VS Code 에서 단위 vs 통합 테스트 구분 실행:

- **단위 (Docker 없이)**: Run configuration 의 Gradle task 를 `:services:{service}:test` 또는 `test` 로 지정. JUnit 직접 실행 시 `@Tag("integration")` 미부착 클래스만 선택.
- **통합 (Docker 필요)**: Gradle task 를 `:services:{service}:integrationTest` 로 지정. JUnit 직접 실행 시 통합 테스트 클래스 단일 선택 또는 `@Tag("integration")` 부착 디렉토리 (`integration/`) 전체 실행.

## 검증 시나리오

빌드 변경 후 다음 6 단계로 검증한다.

```bash
cd backend/msa

# 1. 모든 서비스 test source set 컴파일 확인 (Tag import 누락 잡기)
./gradlew compileTestJava --no-daemon

# 2. 단위/슬라이스만 — 9 개 서비스/인프라 모듈의 :test PASS, 통합 테스트 미선택
./gradlew test --no-daemon --rerun-tasks

# 3. 특정 서비스 통합 테스트 (Docker 필요)
./gradlew :services:auth-service:integrationTest --no-daemon --rerun-tasks

# 4. Kafka 의존 서비스 통합 테스트
./gradlew :services:engagement-service:integrationTest --no-daemon --rerun-tasks

# 5. 단위 → 통합 순서 강제 확인
./gradlew :services:auth-service:test :services:auth-service:integrationTest --no-daemon --rerun-tasks

# 6. XML 리포트 기반 smoke — 13 통합 테스트 클래스 전부가 :test XML 에 absent
#    (단순 *Test 매칭은 RaidTrashSummaryFlowTest 처럼 *IntegrationTest/*IT 접미사 없는 통합 테스트 누락 위험 → 13 클래스 명시)
find services -path "*/build/test-results/test/*.xml" -exec grep -l -E "AuthServiceIntegrationTest|SecurityConfigDenyAllTest|UserServiceIntegrationTest|RobotDeviceIntegrationTest|CollectionEventIntegrationTest|PhotoIntegrationTest|EngagementIntegrationTestBase|ParticipationFlowIntegrationTest|RaidLifecycleIntegrationTest|RaidTrashSummaryFlowTest|RaidTrashSummaryKafkaConsumerIT|TurtleStatsRewardIntegrationTest|MqttBridgeEventConsumerIntegrationTest" {} \;
# 결과 0 줄이어야 함 (1 줄 이상이면 해당 서비스 @Tag 누락)
```

### Windows PowerShell 대안

```powershell
cd backend\msa

.\gradlew compileTestJava --no-daemon
.\gradlew test --no-daemon --rerun-tasks
.\gradlew :services:auth-service:integrationTest --no-daemon --rerun-tasks
.\gradlew :services:engagement-service:integrationTest --no-daemon --rerun-tasks
.\gradlew :services:auth-service:test :services:auth-service:integrationTest --no-daemon --rerun-tasks

Get-ChildItem "services\*\build\test-results\test\*.xml" -ErrorAction SilentlyContinue |
    Select-String -Pattern 'AuthServiceIntegrationTest|SecurityConfigDenyAllTest|UserServiceIntegrationTest|RobotDeviceIntegrationTest|CollectionEventIntegrationTest|PhotoIntegrationTest|EngagementIntegrationTestBase|ParticipationFlowIntegrationTest|RaidLifecycleIntegrationTest|RaidTrashSummaryFlowTest|RaidTrashSummaryKafkaConsumerIT|TurtleStatsRewardIntegrationTest|MqttBridgeEventConsumerIntegrationTest'
```

## CI 동작

- **push CI (`.spring-test` stage)**: `./gradlew :{service}:test` 만 실행 → 통합 테스트 자동 제외 → docker daemon 부재 환경에서도 PASS
- **통합 테스트 회귀 감지**: 후속 nightly schedule pipeline 도입 시 docker daemon 보유 runner 에서 `:integrationTest` 일괄 실행 예정 (인프라 책임)
- **로컬 머지 직전 검증**: 작업자가 `:integrationTest` 를 로컬에서 실행하여 PASS 확인 후 MR 생성 권장

## 후속 가이드

### Testcontainers reuse (선택)

로컬 통합 테스트 반복 실행 시 컨테이너 기동 비용을 줄이려면 Testcontainers reuse 기능을 활성화한다.

```properties
# ~/.testcontainers.properties
testcontainers.reuse.enable=true
```

JUnit 의 `@Container` 필드를 `static` 으로 선언 + `withReuse(true)` 호출 시 적용됨. CI 환경에서는 reuse 비활성 권장 (격리 우선).

### 트러블슈팅

| 증상 | 원인 | 조치 |
|---|---|---|
| `:integrationTest` 가 0 개 테스트 실행 | `tasks.withType<Test>().configureEach` 가 신규 `integrationTest` 까지 잡아 include/exclude 동시 적용 | `tasks.named<Test>("test") { excludeTags(...) }` 로 변경 |
| `:integrationTest` 가 `testClassesDirs not set` 에러 | root subprojects scope 의 type-safe accessor 미적용 | `extensions.getByType<SourceSetContainer>().named("test").get()` 안정 접근 사용 + `import org.gradle.api.tasks.SourceSetContainer` 추가 |
| `compileTestJava` fail (특정 서비스만) | 해당 서비스 통합 테스트 클래스의 `@Tag` import 누락 또는 오타 | `import org.junit.jupiter.api.Tag;` 추가 확인 |
| Testcontainers `IllegalStateException: Could not find a valid Docker environment` | 로컬 Docker daemon 미가용 | Docker Desktop 기동 또는 `:test` 만 실행 (통합은 회피) |
| `:test :integrationTest` 호출 시 순서가 뒤바뀜 | `shouldRunAfter` 사용 (soft ordering 무시 가능) | `mustRunAfter(tasks.named("test"))` 로 변경 |
