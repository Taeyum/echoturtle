package kr.echoturtle.mqttbridge.domain;

import java.util.Map;

/**
 * MQTT 업링크 이벤트를 Kafka 로 발행하는 Port 인터페이스.
 *
 * <p>Clean Architecture Port/Adapter 패턴 — infrastructure 계층의 MQTT 핸들러가
 * application 계층에 직접 의존하지 않고 이 도메인 포트 인터페이스에만 의존한다.
 * application 계층의 {@code UplinkBridgeService} 가 이 포트를 구현한다.</p>
 *
 * @since 2026-05-10
 */
public interface UplinkEventPort {

    /**
     * 로봇 상태 페이로드를 Kafka 에 발행한다.
     *
     * @param deviceId 로봇(디바이스) 식별자
     * @param payload  로봇 상태 페이로드
     */
    void publishRobotStatus(String deviceId, RobotStatusPayload payload);

    /**
     * 로봇 텔레메트리 페이로드를 Kafka 에 발행한다.
     *
     * @param deviceId 로봇(디바이스) 식별자
     * @param payload  로봇 텔레메트리 페이로드
     */
    void publishRobotTelemetry(String deviceId, RobotTelemetryPayload payload);

    /**
     * 쓰레기 감지 데이터를 Kafka 에 발행한다.
     *
     * <p>eco-turtle MQTT envelope 의 {@code type="trash_detected"} 수신 메시지를
     * {@code turtle.trash.detected.v1} Kafka 토픽으로 bridge 한다.
     * feature flag {@code echoturtle.mqtt-bridge.trash-detection.kafka-publish-enabled} 가
     * {@code false} 이면 발행 없이 반환한다.
     * data 내부 역직렬화는 후속 Story scope 에서 처리하며, 현재는 {@code Map<String,Object>} 로 전달한다.</p>
     *
     * @param deviceId 감지를 수행한 로봇(디바이스) 식별자
     * @param envelope 수신된 MqttEnvelope (type="trash_detected")
     */
    void publishTrashDetection(String deviceId, MqttEnvelope envelope);
}
