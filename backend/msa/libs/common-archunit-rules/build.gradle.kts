dependencies {
    api("com.tngtech.archunit:archunit-junit5:1.3.0")

    // NoSelfConsume / KafkaConsumerMustVerifyCeSource rule이 참조하는 어노테이션 FQN 제공
    // compileOnly: 룰 라이브러리 사용 서비스에서 이미 spring-kafka를 가지므로 전이 의존 금지
    compileOnly("org.springframework.kafka:spring-kafka")

    // junit-platform-launcher 버전 정렬 — archunit-junit5-engine이 1.10.2를 요구하지만
    // spring-boot-starter-test가 상위 버전으로 올리므로 명시적으로 통일한다.
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // NoSelfConsume 테스트 fixture에서 @KafkaListener / KafkaTemplate 실제 클래스 사용
    testImplementation("org.springframework.kafka:spring-kafka")
}
