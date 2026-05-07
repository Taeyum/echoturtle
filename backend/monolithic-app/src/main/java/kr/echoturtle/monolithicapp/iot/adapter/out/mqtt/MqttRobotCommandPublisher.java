package kr.echoturtle.monolithicapp.iot.adapter.out.mqtt;

import kr.echoturtle.monolithicapp.iot.application.port.out.RobotCommandPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 로봇 명령 하향 발신 Outbound Port Stub 구현체.
 *
 * <p>현재 모놀리식 단계에서 명령 발신은 미구현이다.
 * 호출 시 {@link UnsupportedOperationException} 을 던져 의도하지 않은 호출을 즉시 감지한다.</p>
 * <p>후속 멀티모듈 단계 (Gradle 멀티모듈) 시점에 실제 MQTT publish 구현체로 교체된다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
public class MqttRobotCommandPublisher implements RobotCommandPublisher {

    /**
     * 명령 발신 호출 — 현재 모놀리식 단계에서는 항상 UnsupportedOperationException 을 던진다.
     *
     * @param deviceId    대상 로봇 디바이스 식별자
     * @param commandType 명령 유형
     * @param payload     명령 페이로드 JSON 문자열
     * @throws UnsupportedOperationException 현재 모놀리식 단계에서 호출 시
     * @since 2026-05
     */
    @Override
    public void publish(final String deviceId, final String commandType, final String payload) {
        log.warn("RobotCommandPublisher.publish 호출됨 — 후속 멀티모듈 단계 이후 활성화 예정. deviceId={}, commandType={}",
                deviceId, commandType);
        throw new UnsupportedOperationException(
                "Outbound MQTT not implemented in monolithic phase — 현재 모놀리식 단계는 수신 단방향만 구현되어 있다."
        );
    }
}
