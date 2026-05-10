package kr.echoturtle.common.archunitrules.fixture.selfconsume;

import org.springframework.kafka.annotation.KafkaListener;

/**
 * NoSelfConsume 테스트용 self-consume 위반 consumer fixture.
 *
 * <p>같은 패키지(selfconsume) 내에서 {@code SelfConsumeProducer}가 produce하는
 * {@code TOPIC_FOO}({@code "turtle.foo.v1"}) 를 consume하여 self-consume 위반을 유발한다.</p>
 */
public class SelfConsumeConsumer {

    /**
     * {@code SelfConsumeProducer.TOPIC_FOO} 와 동일한 상수 이름을 consume한다.
     *
     * <p>이 메서드는 NoSelfConsume rule 위반 fixture이다. 프로덕션 코드에서는 절대 이런 패턴을 사용하지 않는다.</p>
     *
     * @param message 수신된 메시지
     */
    @KafkaListener(topics = SelfConsumeProducer.TOPIC_FOO)
    public void consume(String message) {
        // 위반 fixture — 의도적으로 같은 패키지의 producer topic을 consume한다
    }
}
