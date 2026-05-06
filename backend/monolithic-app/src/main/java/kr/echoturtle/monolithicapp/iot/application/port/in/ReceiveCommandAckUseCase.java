package kr.echoturtle.monolithicapp.iot.application.port.in;

import kr.echoturtle.monolithicapp.iot.application.event.CommandAckedEvent;

/**
 * 명령 ACK 이벤트 수신 유스케이스 인터페이스.
 *
 * <p>모놀리식 단계에서 명령 발신은 미구현. ACK 수신은 파이프라인 검증 목적으로만 처리한다.</p>
 *
 * @since 2026-05
 */
public interface ReceiveCommandAckUseCase {

    /**
     * 명령 확인 응답 이벤트를 처리하여 로깅 및 이벤트 원본을 저장한다.
     *
     * @param event 수신된 명령 ACK Spring 이벤트
     * @since 2026-05
     */
    void handle(CommandAckedEvent event);
}
