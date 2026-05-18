plugins {
    id("org.springframework.boot") version "3.5.13"
    id("io.spring.dependency-management") version "1.1.7"
    id("java")
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:2024.0.0")
        mavenBom("org.springframework.boot:spring-boot-dependencies:3.5.13")
        // Spring Boot 3.5 BOM 의 resilience4j 2.2.0 강제 정합을 override.
        // 2.2.0 의 resilience4j-spring6 jar 에는 RxJava3FallbackDecorator 클래스가
        // 없으나 starter 의 FallbackConfigurationOnMissingBean 이 reflection 으로 참조하여
        // NoClassDefFoundError 발생. resilience4j BOM 2.3.0 으로 통일하여 fix.
        mavenBom("io.github.resilience4j:resilience4j-bom:2.3.0")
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

    // Eureka client
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-client")

    // JPA + PostgreSQL + Flyway
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.hibernate.orm:hibernate-spatial")
    runtimeOnly("org.postgresql:postgresql")
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")

    // Kafka
    implementation("org.springframework.kafka:spring-kafka")

    // Resilience4j — CircuitBreaker + Retry (cross-service 호출 장애 격리)
    // resilience4j-spring-boot3 의 SpringBootCommonConfiguration 이 reflection 으로
    // io.github.resilience4j.spring6.fallback.RxJava3FallbackDecorator 를 참조한다.
    // Spring Boot 3.5 BOM 이 resilience4j 를 2.2.0 으로 downgrade 하면서
    // 해당 decorator 클래스가 resilience4j-rxjava3 별도 모듈로 분리되어
    // resilience4j-spring-boot3 transitive 에 포함되지 않는다.
    // 명시적으로 resilience4j-rxjava3 를 추가하여 NoClassDefFoundError 방지.
    implementation("org.springframework.boot:spring-boot-starter-aop")
    implementation("io.github.resilience4j:resilience4j-spring-boot3:2.3.0")
    implementation("io.github.resilience4j:resilience4j-rxjava3:2.3.0")

    // Prometheus 메트릭
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    // Lombok
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    // 테스트
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.springframework.kafka:spring-kafka-test")
    testImplementation("org.testcontainers:postgresql")
    testImplementation("org.testcontainers:kafka")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.3.0")
    testImplementation(project(":libs:common-archunit-rules"))
    testImplementation("org.awaitility:awaitility:4.2.2")
}
