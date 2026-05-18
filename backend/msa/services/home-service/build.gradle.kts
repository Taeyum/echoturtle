plugins {
    id("org.springframework.boot") version "3.5.13"
    id("io.spring.dependency-management") version "1.1.7"
    id("java")
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:2024.0.0")
        mavenBom("org.springframework.boot:spring-boot-dependencies:3.5.13")
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

dependencies {
    // common 모듈
    implementation(project(":libs:common-domain"))
    implementation(project(":libs:common-web"))
    implementation(project(":libs:common-security"))
    implementation(project(":libs:common-infra"))
    implementation(project(":libs:common-event"))

    // Spring Boot Web / Actuator / Validation
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // WebClient — composite BFF 호출 전용 (webflux 전체 스택 전환 금지)
    implementation("org.springframework.boot:spring-boot-starter-webflux")

    // Eureka client
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-client")

    // Resilience4j — CircuitBreaker + Retry (cross-service 호출 장애 격리)
    // spring-cloud-dependencies BOM 이 spring6 모듈을 2.2.0 으로 downgrade 하여
    // spring-boot3 2.3.0 jar 의 FallbackConfigurationOnMissingBean 과 버전 불일치가 발생한다.
    // spring6 모듈도 2.3.0 으로 강제하여 클래스 참조를 일치시킨다.
    implementation("org.springframework.boot:spring-boot-starter-aop")
    implementation("io.github.resilience4j:resilience4j-spring-boot3:2.3.0")
    implementation("io.github.resilience4j:resilience4j-spring6:2.3.0")

    // Prometheus 메트릭
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    // Lombok
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    // 테스트
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation(project(":libs:common-archunit-rules"))
}
