dependencies {
    api(project(":libs:common-domain"))
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    api("org.springframework.kafka:spring-kafka")
    api("io.cloudevents:cloudevents-core:3.0.0")
    api("io.cloudevents:cloudevents-json-jackson:3.0.0")
}
