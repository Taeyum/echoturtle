package kr.echoturtle.mqttbridge.domain;

import java.util.Map;

/**
 * 서버 → 로봇 명령 이벤트 페이로드.
 *
 * <p>Kafka {@code turtle.robot.command.v1} 토픽에서 consume 하여
 * MQTT {@code robot/{robotId}/command} 토픽으로 발행한다.</p>
 *
 * @param robotId   대상 로봇 식별자
 * @param command   명령 유형 (예: MOVE, COLLECT, RETURN, STOP)
 * @param params    명령 파라미터 맵 (키: 파라미터명, 값: 파라미터 값)
 * @since 2026-05-10
 */
public record RobotCommandPayload(
        String robotId,
        String command,
        Map<String, Object> params
) {}
