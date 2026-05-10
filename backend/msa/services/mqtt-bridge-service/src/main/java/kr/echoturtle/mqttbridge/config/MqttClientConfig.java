package kr.echoturtle.mqttbridge.config;

import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.mqtt.core.DefaultMqttPahoClientFactory;
import org.springframework.integration.mqtt.core.MqttPahoClientFactory;
import org.springframework.messaging.MessageChannel;

/**
 * MQTT Paho 클라이언트 팩토리 및 메시지 채널 설정.
 *
 * <p>{@link MqttProperties} 를 주입받아 Eclipse Paho MQTT 클라이언트 팩토리와
 * 업링크/다운링크 메시지 채널을 등록한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(MqttProperties.class)
public class MqttClientConfig {

    /**
     * MQTT Paho 클라이언트 팩토리를 구성한다.
     *
     * <p>자동 재연결({@code setAutomaticReconnect(true)}) 과 keepAlive(60초) 를 활성화한다.</p>
     *
     * @param props MQTT broker 연결 설정
     * @return {@link MqttPahoClientFactory} 인스턴스
     */
    @Bean
    public MqttPahoClientFactory mqttClientFactory(final MqttProperties props) {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setServerURIs(new String[]{props.broker().url()});
        options.setUserName(props.broker().username());
        options.setPassword(props.broker().password().toCharArray());
        options.setCleanSession(false);
        options.setAutomaticReconnect(true);
        options.setKeepAliveInterval(60);
        options.setConnectionTimeout(10);

        DefaultMqttPahoClientFactory factory = new DefaultMqttPahoClientFactory();
        factory.setConnectionOptions(options);
        return factory;
    }

    /**
     * 업링크(MQTT → Kafka) 수신 메시지 채널을 등록한다.
     *
     * @return 업링크 {@link MessageChannel}
     */
    @Bean
    public MessageChannel mqttUplinkChannel() {
        return new DirectChannel();
    }

    /**
     * 다운링크(Kafka → MQTT) 발행 메시지 채널을 등록한다.
     *
     * @return 다운링크 {@link MessageChannel}
     */
    @Bean
    public MessageChannel mqttDownlinkChannel() {
        return new DirectChannel();
    }
}
