package kr.echoturtle.mqttbridge.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MQTT broker 연결 및 토픽 설정 프로퍼티.
 *
 * <p>{@code mqtt.broker.*} 와 {@code mqtt.topics.*} 하위 프로퍼티를 바인딩한다.</p>
 *
 * @param broker broker 연결 설정
 * @param topics 업링크/다운링크 토픽 목록
 * @since 2026-05-10
 */
@ConfigurationProperties(prefix = "mqtt")
public record MqttProperties(Broker broker, Topics topics) {

    /**
     * MQTT broker 연결 설정.
     *
     * @param url      broker URL (예: {@code tcp://localhost:1883})
     * @param clientId MQTT 클라이언트 식별자
     * @param username 인증 사용자명
     * @param password 인증 패스워드
     */
    public record Broker(String url, String clientId, String username, String password) {}

    /**
     * 업링크 및 다운링크 토픽 목록.
     *
     * @param uplink   로봇 → 백엔드 방향 구독 토픽 패턴 목록
     * @param downlink 백엔드 → 로봇 방향 명령 토픽 패턴 목록
     */
    public record Topics(List<String> uplink, List<String> downlink) {}
}
