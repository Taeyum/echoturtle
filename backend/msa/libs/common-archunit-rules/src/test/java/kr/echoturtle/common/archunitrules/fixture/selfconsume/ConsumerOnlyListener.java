package kr.echoturtle.common.archunitrules.fixture.selfconsume;

import org.springframework.kafka.annotation.KafkaListener;

/**
 * NoSelfConsume 테스트용 정상 consumer fixture.
 *
 * <p>같은 패키지(selfconsume) 내에 producer가 없는 별도 topic을 consume하므로
 * self-consume 위반이 아니다.</p>
 */
public class ConsumerOnlyListener {

    /**
     * 같은 패키지 내 producer가 없는 topic을 consume한다.
     *
     * <p>이 메서드는 NoSelfConsume rule 통과 fixture이다.</p>
     *
     * @param message 수신된 메시지
     */
    @KafkaListener(topics = "turtle.bar.v1")
    public void consume(String message) {
        // 정상 fixture — producer가 없는 외부 topic을 consume한다
    }
}
