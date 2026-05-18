package kr.echoturtle.robotdevice.domain;

import java.util.Map;

/**
 * 서버 → 로봇 명령 이벤트 페이로드.
 *
 * <p>Kafka {@code turtle.robot.command.v1} 토픽으로 발행되어
 * mqtt-bridge-service 가 MQTT {@code eco-turtle/robots/{robotId}/commands} 로 relay 한다.</p>
 *
 * <p>mqtt-bridge-service 의 동명 레코드와 구조적으로 동일해야 한다.
 * 필드 추가·변경 시 mqtt-bridge-service 의 역직렬화 계약을 함께 갱신한다.</p>
 *
 * @param robotId 대상 로봇 식별자 (TURTLE-NNN 형식)
 * @param command 명령 유형 이름 ({@link kr.echoturtle.common.event.iot.RobotCommandAction} 열거형 이름)
 * @param params  명령별 추가 파라미터 맵
 * @since 2026-05-18
 */
public record RobotCommandPayload(
        String robotId,
        String command,
        Map<String, Object> params
) {}
