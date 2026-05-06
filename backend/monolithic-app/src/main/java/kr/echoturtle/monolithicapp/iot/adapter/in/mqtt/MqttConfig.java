package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt;

import kr.echoturtle.monolithicapp.iot.config.IotMqttProperties;
import lombok.RequiredArgsConstructor;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.mqtt.core.Mqttv5ClientManager;
import org.springframework.integration.mqtt.inbound.Mqttv5PahoMessageDrivenChannelAdapter;
import org.springframework.messaging.MessageChannel;

import java.util.UUID;

/**
 * Spring Integration MQTT 연결 및 Inbound Channel Adapter 설정.
 *
 * <p>EMQX 5.6.x MQTT 5.0 단일 노드에 연결한다.</p>
 * <p>MQTT subscriber thread 를 {@code iotInboundChannel} DirectChannel 로 전달하여
 * broker EventLoop 를 차단하지 않는다.</p>
 * <p>수신 4토픽 구독 — {@code turtle/+/sensor/in}, {@code turtle/+/pose/in},
 * {@code turtle/+/status/in}, {@code turtle/+/ack/in}.</p>
 * <p>per-topic QoS — sensor=1, pose=0, status=1, ack=1.</p>
 *
 * @since 2026-05
 */
@Configuration
@EnableConfigurationProperties(IotMqttProperties.class)
@RequiredArgsConstructor
public class MqttConfig {

    private static final String CHANNEL_NAME = "iotInboundChannel";

    /** 수신 4토픽 — {@code /in} suffix 로 echo loop 차단 */
    private static final String TOPIC_SENSOR  = "turtle/+/sensor/in";
    private static final String TOPIC_POSE    = "turtle/+/pose/in";
    private static final String TOPIC_STATUS  = "turtle/+/status/in";
    private static final String TOPIC_ACK     = "turtle/+/ack/in";

    /** per-topic QoS 배열 (topic 선언 순서와 동일) */
    private static final int[] QOS_ARRAY = {1, 0, 1, 1};

    private final IotMqttProperties properties;

    /**
     * MQTT 메시지 수신 채널을 생성한다.
     *
     * @return IoT inbound DirectChannel
     * @since 2026-05
     */
    @Bean(name = CHANNEL_NAME)
    public MessageChannel iotInboundChannel() {
        return new DirectChannel();
    }

    /**
     * MQTT 5.0 연결 옵션을 생성한다.
     *
     * <p>cleanStart=false(persistent session), keepAliveInterval,
     * automaticReconnect 를 적용하여 broker 재기동 시 자동 재연결 및 QoS 1 pending 메시지를 회수한다.</p>
     *
     * @return 설정이 적용된 MqttConnectionOptions
     * @since 2026-05
     */
    @Bean
    public MqttConnectionOptions mqttConnectionOptions() {
        final MqttConnectionOptions options = new MqttConnectionOptions();
        options.setServerURIs(new String[]{this.properties.brokerUri()});
        options.setUserName(this.properties.username());
        options.setPassword(this.properties.password().getBytes());
        options.setKeepAliveInterval(this.properties.keepAliveIntervalSeconds());
        options.setCleanStart(this.properties.cleanStart());
        options.setAutomaticReconnect(this.properties.automaticReconnect());
        options.setConnectionTimeout(this.properties.connectionTimeoutSeconds());
        return options;
    }

    /**
     * MQTT v5 클라이언트 매니저를 생성한다.
     *
     * <p>clientId 에 UUID suffix 를 붙여 동일 broker 에 다중 인스턴스 배포 시 충돌을 방지한다.</p>
     *
     * @param connectionOptions MQTT 연결 옵션
     * @return Mqttv5ClientManager
     * @since 2026-05
     */
    @Bean
    public Mqttv5ClientManager mqttv5ClientManager(final MqttConnectionOptions connectionOptions) {
        final String clientId = this.properties.clientIdPrefix() + "-" + UUID.randomUUID();
        return new Mqttv5ClientManager(connectionOptions, clientId);
    }

    /**
     * IoT 수신 4토픽을 구독하는 Inbound Channel Adapter 를 생성한다.
     *
     * <p>{@code setQos(int[])} 로 토픽별 QoS 를 개별 지정한다.</p>
     *
     * @param clientManager MQTT v5 클라이언트 매니저
     * @return 초기화된 Inbound Channel Adapter
     * @since 2026-05
     */
    @Bean
    public Mqttv5PahoMessageDrivenChannelAdapter mqttInboundAdapter(
            final Mqttv5ClientManager clientManager) {
        final Mqttv5PahoMessageDrivenChannelAdapter adapter =
                new Mqttv5PahoMessageDrivenChannelAdapter(
                        clientManager,
                        TOPIC_SENSOR, TOPIC_POSE, TOPIC_STATUS, TOPIC_ACK
                );
        adapter.setQos(QOS_ARRAY);
        adapter.setOutputChannelName(CHANNEL_NAME);
        return adapter;
    }
}
