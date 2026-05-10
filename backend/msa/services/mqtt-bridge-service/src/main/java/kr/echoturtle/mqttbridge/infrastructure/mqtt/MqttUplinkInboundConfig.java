package kr.echoturtle.mqttbridge.infrastructure.mqtt;

import kr.echoturtle.mqttbridge.config.MqttProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.integration.mqtt.core.MqttPahoClientFactory;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;

/**
 * MQTT 업링크 인바운드 채널 어댑터 설정.
 *
 * <p>EMQX broker 로부터 로봇 상태/텔레메트리 토픽을 subscribe 하여
 * {@code mqttUplinkChannel} 에 메시지를 전달한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class MqttUplinkInboundConfig {

    /**
     * MQTT 업링크 인바운드 채널 어댑터를 등록한다.
     *
     * <p>{@code mqtt.topics.uplink} 에 정의된 MQTT 토픽을 subscribe 하고
     * 수신 메시지를 {@code mqttUplinkChannel} 에 전달한다.</p>
     *
     * @param factory        MQTT Paho 클라이언트 팩토리
     * @param props          MQTT 연결 및 토픽 설정
     * @param uplinkChannel  업링크 메시지 채널
     * @return {@link MqttPahoMessageDrivenChannelAdapter} 인스턴스
     */
    @Bean
    public MqttPahoMessageDrivenChannelAdapter mqttUplinkAdapter(
            final MqttPahoClientFactory factory,
            final MqttProperties props,
            final MessageChannel mqttUplinkChannel) {

        String[] topics = props.topics().uplink().toArray(String[]::new);
        String clientId = props.broker().clientId() + "-uplink";

        MqttPahoMessageDrivenChannelAdapter adapter =
                new MqttPahoMessageDrivenChannelAdapter(clientId, factory, topics);
        adapter.setCompletionTimeout(5000);
        adapter.setConverter(new DefaultPahoMessageConverter());
        adapter.setQos(1);
        adapter.setOutputChannel(mqttUplinkChannel);
        return adapter;
    }

    /**
     * 업링크 채널 메시지를 처리하는 핸들러를 등록한다.
     *
     * <p>실제 메시지 라우팅은 {@link MqttUplinkMessageHandler} 가 담당한다.</p>
     *
     * @param uplinkHandler 업링크 메시지 핸들러
     * @return {@link MessageHandler} 인스턴스
     */
    @Bean
    @ServiceActivator(inputChannel = "mqttUplinkChannel")
    public MessageHandler mqttUplinkActivator(final MqttUplinkMessageHandler uplinkHandler) {
        return uplinkHandler;
    }
}
