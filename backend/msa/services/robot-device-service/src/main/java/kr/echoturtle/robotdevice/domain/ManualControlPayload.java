package kr.echoturtle.robotdevice.domain;

/**
 * 서버 → 로봇 수동 제어 이벤트 페이로드.
 *
 * <p>Kafka {@code turtle.robot.manual-control.v1} 토픽으로 발행되어
 * mqtt-bridge-service 가 MQTT {@code eco-turtle/robots/{robotId}/manual-control} 로 relay 한다.</p>
 *
 * <p>mqtt-bridge-service 의 동명 구조와 계약적으로 동일해야 한다.
 * 필드 추가·변경 시 mqtt-bridge-service 의 역직렬화 계약을 함께 갱신한다.</p>
 *
 * @param robotId  대상 로봇 식별자 (TURTLE-NNN 형식)
 * @param linearX  선형 속도 (m/s) — 범위 [-1.0, 1.0]
 * @param angularZ 각속도 (rad/s) — 범위 [-1.0, 1.0]
 * @since 2026-05-19
 */
public record ManualControlPayload(
        String robotId,
        double linearX,
        double angularZ
) {}
