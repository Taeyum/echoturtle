package kr.echoturtle.common.archunitrules.fixture.selfconsume;

import org.springframework.kafka.core.KafkaTemplate;

/**
 * NoSelfConsume 테스트용 producer fixture.
 *
 * <p>같은 패키지(selfconsume) 내에서 {@code KafkaTemplate.send()}로
 * {@code TOPIC_FOO}({@code "turtle.foo.v1"}) topic을 발행한다.
 * ArchUnit 스캔 시 {@code TOPIC_FOO} static final String 필드 값이
 * producer topic 후보로 수집된다.</p>
 *
 * <p>이 클래스는 NoSelfConsume rule 위반 감지 검증을 위한 fixture이다.</p>
 */
public class SelfConsumeProducer {

    /** self-consume 테스트를 위한 producer topic 상수. */
    public static final String TOPIC_FOO = "turtle.foo.v1";

    private final KafkaTemplate<String, String> kafkaTemplate;

    public SelfConsumeProducer(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * {@code TOPIC_FOO} topic으로 메시지를 발행한다.
     *
     * @param message 발행할 메시지
     */
    public void publish(String message) {
        this.kafkaTemplate.send(TOPIC_FOO, message);
    }
}
