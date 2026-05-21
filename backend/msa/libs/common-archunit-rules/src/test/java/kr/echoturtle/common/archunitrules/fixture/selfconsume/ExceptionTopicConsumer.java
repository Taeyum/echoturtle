package kr.echoturtle.common.archunitrules.fixture.selfconsume;

import org.springframework.kafka.annotation.KafkaListener;

/**
 * NoSelfConsume 테스트용 예외 허용 consumer fixture.
 *
 * <p>{@link kr.echoturtle.common.archunitrules.NoSelfConsume#DEFAULT_EXCEPTIONS}에
 * 포함된 topic을 consume하므로 예외 처리되어 위반으로 감지되지 않아야 한다.</p>
 */
public class ExceptionTopicConsumer {

    /**
     * DEFAULT_EXCEPTIONS에 포함된 topic을 consume한다.
     *
     * <p>이 메서드는 NoSelfConsume rule 예외 처리 검증 fixture이다.</p>
     *
     * @param message 수신된 메시지
     */
    @KafkaListener(topics = "turtle.engagement.leveled-up.v1")
    public void consume(String message) {
        // 예외 허용 fixture — DEFAULT_EXCEPTIONS topic은 Modulith 내부 통신으로 허용된다
    }
}
