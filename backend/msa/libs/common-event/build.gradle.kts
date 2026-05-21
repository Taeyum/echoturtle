dependencies {
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    api("org.springframework.boot:spring-boot-starter-validation")
    api("org.springframework.kafka:spring-kafka")
    api("io.cloudevents:cloudevents-core:3.0.0")
    api("io.cloudevents:cloudevents-json-jackson:3.0.0")
    // ShedLock: multi-pod 환경의 PollingOutboxRelay 중복 실행 방어
    implementation("net.javacrumbs.shedlock:shedlock-spring:6.9.1")
    "testImplementation"("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")
}
