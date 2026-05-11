package kr.echoturtle.mqttbridge.infrastructure.mqtt;

import kr.echoturtle.mqttbridge.config.MqttProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.integration.mqtt.core.MqttPahoClientFactory;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;
import org.springframework.messaging.MessageHandler;

/**
 * MQTT 다운링크 아웃바운드 채널 어댑터 설정.
 *
 * <p>Kafka 에서 consume 한 로봇 명령을 EMQX broker 로 발행하는
 * {@link MqttPahoMessageHandler} 를 등록한다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
@RequiredArgsConstructor
public class MqttDownlinkOutboundConfig {

    /**
     * MQTT 다운링크 아웃바운드 메시지 핸들러를 등록한다.
     *
     * <p>{@code mqttDownlinkChannel} 에 전달된 메시지를 MQTT 로 발행한다.
     * 비동기 전송을 사용하며 완료 시간은 5000ms 로 제한한다.</p>
     *
     * @param factory MQTT Paho 클라이언트 팩토리
     * @param props   MQTT 연결 설정
     * @return MQTT 아웃바운드 {@link MessageHandler}
     */
    @Bean
    @ServiceActivator(inputChannel = "mqttDownlinkChannel")
    public MessageHandler mqttDownlinkHandler(
            final MqttPahoClientFactory factory,
            final MqttProperties props) {

        String clientId = props.broker().clientId() + "-downlink";
        MqttPahoMessageHandler handler =
                new MqttPahoMessageHandler(clientId, factory);
        handler.setAsync(true);
        handler.setDefaultQos(1);
        handler.setDefaultTopic("robot/default/command");
        handler.setCompletionTimeout(5000);
        return handler;
    }
}
