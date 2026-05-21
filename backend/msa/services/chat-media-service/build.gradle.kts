plugins {
    id("org.springframework.boot") version "3.5.13"
    id("io.spring.dependency-management") version "1.1.7"
    id("java")
}

group = "kr.echoturtle"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:2024.0.0")
        mavenBom("org.springframework.boot:spring-boot-dependencies:3.5.13")
        mavenBom("software.amazon.awssdk:bom:2.31.26")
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

    // MongoDB (Photo / ChatMessage Document — schema-ownership.md 결정)
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")

    // JPA + PostgreSQL + Flyway (chat PG schema 는 outbox / processed_events 등 cross-cutting infra placeholder 용)
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    runtimeOnly("org.postgresql:postgresql")
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")

    // Kafka
    implementation("org.springframework.kafka:spring-kafka")

    // Prometheus 메트릭
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    // AWS SDK v2 — S3 presigned URL 발급 (S3Presigner 포함)
    implementation("software.amazon.awssdk:s3")
    implementation("software.amazon.awssdk:url-connection-client")

    // WebSocket / STOMP — /ws/chat 실시간 채팅 브로커
    implementation("org.springframework.boot:spring-boot-starter-websocket")

    // nimbus-jose-jwt — JWKS 기반 RS256 자체 검증 (auth-service 와 동일 버전)
    implementation("com.nimbusds:nimbus-jose-jwt:9.37.3")

    // JSpecify null safety 어노테이션
    implementation("org.jspecify:jspecify:1.0.0")

    // Lombok
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    // 테스트
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.kafka:spring-kafka-test")
    testImplementation("org.wiremock:wiremock-standalone:3.13.0")
    testImplementation("org.testcontainers:postgresql")
    testImplementation("org.testcontainers:mongodb")
    testImplementation("org.testcontainers:kafka")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.3.0")
    testImplementation(project(":libs:common-archunit-rules"))
    testImplementation("org.testcontainers:localstack")
}
