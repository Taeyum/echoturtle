package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt;

import kr.echoturtle.monolithicapp.iot.config.IotMqttProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.mqtt.core.Mqttv5ClientManager;
import org.springframework.integration.mqtt.inbound.Mqttv5PahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.Mqttv5PahoMessageHandler;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.util.Assert;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * Spring Integration MQTT 연결 및 Inbound Channel Adapter 설정.
 *
 * <p>Mosquitto 2.0.x MQTT v5 단일 브로커에 연결한다 (compose 네트워크의 {@code mosquitto:1883}).
 * MSA 전환 단계에서 EMQX 로 교체 예정.</p>
 * <p>MQTT subscriber thread 를 {@code iotInboundChannel} DirectChannel 로 전달하여
 * broker EventLoop 를 차단하지 않는다.</p>
 * <p>하드웨어팀 명세에 따라 5채널 구독 —
 * {@code eco-turtle/robots/+/status}, {@code eco-turtle/robots/+/events},
 * {@code eco-turtle/robots/+/errors}, {@code eco-turtle/bins/+/status},
 * {@code eco-turtle/bins/+/events}.</p>
 * <p>모든 토픽 QoS=1 (at-least-once, 하드웨어팀 권고치). retained 메시지 미사용.</p>
 * <p>재기동 후 동일 clientId 로 broker 의 persistent session 을 재사용하여
 * QoS 1 pending 메시지 유실을 방지한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(IotMqttProperties.class)
@RequiredArgsConstructor
public class MqttConfig {

    private static final String CHANNEL_NAME = "iotInboundChannel";
    private static final String OUTBOUND_CHANNEL_NAME = "iotOutboundChannel";
    private static final int OUTBOUND_DEFAULT_QOS = 1;
    private static final boolean OUTBOUND_DEFAULT_RETAINED = false;

    /** 수신 5채널 — 하드웨어팀 정의 {@code eco-turtle/{device_type}/+/{channel}} */
    private static final String TOPIC_ROBOT_STATUS = "eco-turtle/robots/+/status";
    private static final String TOPIC_ROBOT_EVENTS = "eco-turtle/robots/+/events";
    private static final String TOPIC_ROBOT_ERRORS = "eco-turtle/robots/+/errors";
    private static final String TOPIC_BIN_STATUS   = "eco-turtle/bins/+/status";
    private static final String TOPIC_BIN_EVENTS   = "eco-turtle/bins/+/events";

    /** per-topic QoS 배열 (topic 선언 순서와 동일) — 하드웨어팀 권고 일괄 1 */
    private static final int[] QOS_ARRAY = {1, 1, 1, 1, 1};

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
     * <p>cleanStart=false(persistent session), sessionExpiryInterval,
     * keepAliveInterval, automaticReconnect 를 적용하여 broker 재기동 시
     * 자동 재연결 및 QoS 1 pending 메시지를 회수한다.</p>
     * <p>sessionExpiryInterval 을 명시하지 않으면 broker default 가 0(즉시 만료)이므로
     * persistent session 이 무효화된다.</p>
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
        options.setSessionExpiryInterval((long) this.properties.sessionExpiryIntervalSeconds());
        options.setAutomaticReconnect(this.properties.automaticReconnect());
        options.setConnectionTimeout(this.properties.connectionTimeoutSeconds());
        return options;
    }

    /**
     * MQTT v5 클라이언트 매니저를 생성한다.
     *
     * <p>stable clientId({@code prefix-instanceId}) 를 사용하여 재기동 시 broker 의
     * persistent session 을 재사용한다. {@code clientInstanceId} 가 비어 있으면
     * 로컬 hostname 으로 fallback 한다.</p>
     *
     * @param connectionOptions MQTT 연결 옵션
     * @return Mqttv5ClientManager
     * @since 2026-05
     */
    @Bean
    public Mqttv5ClientManager mqttv5ClientManager(final MqttConnectionOptions connectionOptions) {
        final String clientId = this.properties.clientIdPrefix() + "-" + resolveInstanceId();
        Assert.hasText(clientId, "MQTT clientId 를 결정할 수 없습니다.");
        log.info("iot.mqtt.connect clientId={} sessionExpirySec={}",
                clientId, this.properties.sessionExpiryIntervalSeconds());
        return new Mqttv5ClientManager(connectionOptions, clientId);
    }

    /**
     * instanceId 를 결정한다.
     *
     * <p>{@code clientInstanceId} 설정이 존재하면 그 값을 사용하고,
     * 없으면 로컬 hostname 으로 fallback 한다.</p>
     *
     * @return 결정된 instanceId 문자열
     * @since 2026-05
     */
    static String resolveInstanceId(final String clientInstanceId) {
        if (clientInstanceId != null && !clientInstanceId.isBlank()) {
            return clientInstanceId;
        }
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            log.warn("hostname 조회 실패 — 'local-dev' 로 fallback", e);
            return "local-dev";
        }
    }

    private String resolveInstanceId() {
        return resolveInstanceId(this.properties.clientInstanceId());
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
            @Qualifier("mqttv5ClientManager") final Mqttv5ClientManager clientManager) {
        final Mqttv5PahoMessageDrivenChannelAdapter adapter =
                new Mqttv5PahoMessageDrivenChannelAdapter(
                        clientManager,
                        TOPIC_ROBOT_STATUS, TOPIC_ROBOT_EVENTS, TOPIC_ROBOT_ERRORS,
                        TOPIC_BIN_STATUS, TOPIC_BIN_EVENTS
                );
        adapter.setQos(QOS_ARRAY);
        adapter.setOutputChannelName(CHANNEL_NAME);
        return adapter;
    }

    // ===== Outbound (백엔드 → 잿슨 command/manual_control publish) =====

    /**
     * Publish 전용 outbound channel.
     *
     * <p>{@code RobotCommandPublisher} 구현체가 send() 하면 {@link #mqttOutboundHandler}
     * 가 picked-up 해서 broker 로 publish 한다. inbound 와 분리하여 broker EventLoop 영향 최소화.</p>
     *
     * @return outbound DirectChannel
     * @since 2026-05
     */
    @Bean(name = OUTBOUND_CHANNEL_NAME)
    public MessageChannel iotOutboundChannel() {
        return new DirectChannel();
    }

    /**
     * Publish 전용 MQTT v5 클라이언트 매니저.
     *
     * <p>MQTT spec 상 동일 clientId 동시 연결은 broker 가 거부하므로 inbound 와 별도 clientId
     * ({@code prefix-pub-instanceId}) 를 사용한다. 같은 broker 에 별개 persistent session.</p>
     *
     * @param connectionOptions MQTT 연결 옵션 (inbound 와 공유 무방 — 옵션은 immutable)
     * @return outbound 전용 Mqttv5ClientManager
     * @since 2026-05
     */
    @Bean
    public Mqttv5ClientManager mqttv5PublishClientManager(final MqttConnectionOptions connectionOptions) {
        final String publishClientId = this.properties.clientIdPrefix() + "-pub-" + resolveInstanceId();
        Assert.hasText(publishClientId, "MQTT publish clientId 를 결정할 수 없습니다.");
        log.info("iot.mqtt.publish.connect clientId={} sessionExpirySec={}",
                publishClientId, this.properties.sessionExpiryIntervalSeconds());
        return new Mqttv5ClientManager(connectionOptions, publishClientId);
    }

    /**
     * Outbound channel 에서 받은 메시지를 MQTT broker 로 publish 하는 핸들러.
     *
     * <p>토픽은 메시지 헤더의 {@code mqtt_topic} (또는 {@code MqttHeaders.TOPIC}) 으로 동적 주입.
     * 기본 QoS=1 (하드웨어팀 명세 권고), retained=false.</p>
     *
     * @param publishClientManager publish 전용 ClientManager
     * @return @ServiceActivator 가 인식하는 MessageHandler
     * @since 2026-05
     */
    @Bean
    @ServiceActivator(inputChannel = OUTBOUND_CHANNEL_NAME)
    public MessageHandler mqttOutboundHandler(
            @Qualifier("mqttv5PublishClientManager") final Mqttv5ClientManager publishClientManager) {
        final Mqttv5PahoMessageHandler handler = new Mqttv5PahoMessageHandler(publishClientManager);
        handler.setDefaultQos(OUTBOUND_DEFAULT_QOS);
        handler.setDefaultRetained(OUTBOUND_DEFAULT_RETAINED);
        handler.setAsync(false);
        return handler;
    }
}
