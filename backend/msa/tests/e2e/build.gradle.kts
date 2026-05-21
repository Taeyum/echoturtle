/**
 * MSA E2E 인프라 테스트 모듈.
 *
 * <p>9개 서비스 의존성을 가져오지 않는 격리 모듈이다.
 * 외부에서 서비스를 기동한 후 Gateway(http://localhost:8080) 경유로
 * HTTP 시나리오를 실행하는 E2E 테스트 전용 classpath를 제공한다.</p>
 *
 * <p>빌드 없이 plain JUnit 5 로만 실행되므로 Spring Boot Plugin 을 적용하지 않는다.
 * 모든 의존성은 testImplementation 스코프로 선언한다.</p>
 */

plugins {
    java
}

dependencies {
    // Spring Test 슬라이스 없이 plain JUnit 5 사용 — BOM 으로 버전 통일
    testImplementation("org.springframework.boot:spring-boot-starter-test")

    // HTTP 클라이언트 (RestClient — Spring 6.1 이상)
    testImplementation("org.springframework:spring-web")

    // JdbcTemplate — engagement DB 직접 INSERT fixture
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    testRuntimeOnly("org.postgresql:postgresql")

    // 비동기 검증 (Kafka 이벤트 전파 대기)
    testImplementation("org.awaitility:awaitility:4.2.2")

    // AssertJ (spring-boot-starter-test 포함이지만 명시)
    testImplementation("org.assertj:assertj-core")

    // JSpecify null safety 어노테이션
    testImplementation("org.jspecify:jspecify:1.0.0")
}

/**
 * e2e 모듈 test task.
 *
 * <p>기본 실행({@code ./gradlew :tests:e2e:test}) 시에는 9 service 외부 기동 없이
 * {@code @Tag("e2e-bootstrap")} smoke 만 실행된다.</p>
 *
 * <p>실제 E2E 시나리오({@code @Tag("e2e")}) 를 포함하려면 외부 stack 을 먼저 기동한 후
 * {@code -Pe2e=true} 또는 {@code -De2e.enabled=true} 옵션을 추가한다:</p>
 *
 * <pre>
 *   ./gradlew :tests:e2e:test -Pe2e=true
 *   ./gradlew :tests:e2e:test -De2e.enabled=true
 * </pre>
 */
tasks.named<Test>("test") {
    val e2eEnabled = providers.systemProperty("e2e.enabled")
        .orElse(providers.gradleProperty("e2e"))
        .map(String::toBoolean)
        .orElse(false)

    useJUnitPlatform {
        // integration tag 는 각 service 모듈 전용 — 이 모듈은 e2e tag 를 사용
        excludeTags("integration")
        // 9 service 기동 없이 호출하면 @Tag("e2e") 시나리오가 외부 스택에 연결 시도하여 실패하므로
        // e2e.enabled=true 가 아닌 경우 해당 tag 를 제외한다
        if (!e2eEnabled.get()) {
            excludeTags("e2e")
        }
    }
    // 9 service 기동 없이 실행하는 smoke 만 포함하므로 JVM heap 을 최소화
    jvmArgs("-Xmx256m")
}
