plugins {
    id("org.springframework.boot") version "3.5.13"
    id("io.spring.dependency-management") version "1.1.7"
    id("java")
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:2024.0.0")
    }
}

dependencies {
    implementation("org.springframework.cloud:spring-cloud-starter-gateway")
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-client")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    // JWT RS256/JWKS 검증 (spring-security-oauth2-resource-server 포함)
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")

    // local HS256 fallback 용 (auth-service 미구현 시점 local 개발용)
    implementation("io.jsonwebtoken:jjwt-api:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.6")

    // Prometheus 메트릭
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    testImplementation("io.projectreactor:reactor-test")
    // 테스트용 JWK/JWT 발급
    testImplementation("com.nimbusds:nimbus-jose-jwt:9.37.3")
}
