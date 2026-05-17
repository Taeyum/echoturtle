package kr.echoturtle.monolithicapp.iot.adapter.out.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto.CommandEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto.ManualControlEnvelope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;

import java.time.OffsetDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("MqttRobotCommandPublisher")
class MqttRobotCommandPublisherTest {

    @Mock
    private MessageChannel outboundChannel;

    private ObjectMapper objectMapper;
    private MqttRobotCommandPublisher sut;

    @BeforeEach
    void setUp() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.sut = new MqttRobotCommandPublisher(outboundChannel, objectMapper);
        when(outboundChannel.send(org.mockito.ArgumentMatchers.any(Message.class))).thenReturn(true);
    }

    @Test
    @DisplayName("publishCommand — 토픽 헤더 + snake_case JSON 직렬화")
    void publishCommand_setsTopicHeader() throws Exception {
        final CommandEnvelope env = new CommandEnvelope(
                "msg_20260517_abcd1234",
                "command",
                "turtle_small_001",
                "작은 거북이",
                OffsetDateTime.parse("2026-05-17T15:00:00+09:00"),
                "cmd_20260517_abcd1234",
                Map.of("action", "START_PATROL")
        );

        sut.publishCommand("turtle_small_001", env);

        final ArgumentCaptor<Message<?>> captor = ArgumentCaptor.forClass(Message.class);
        verify(outboundChannel).send(captor.capture());
        final Message<?> message = captor.getValue();

        assertThat(message.getHeaders().get(MqttHeaders.TOPIC))
                .isEqualTo("eco-turtle/robots/turtle_small_001/commands");

        final String json = (String) message.getPayload();
        final ObjectNode node = (ObjectNode) objectMapper.readTree(json);
        assertThat(node.get("message_id").asText()).isEqualTo("msg_20260517_abcd1234");
        assertThat(node.get("type").asText()).isEqualTo("command");
        assertThat(node.get("robot_id").asText()).isEqualTo("turtle_small_001");
        assertThat(node.get("robot_name").asText()).isEqualTo("작은 거북이");
        assertThat(node.get("command_id").asText()).isEqualTo("cmd_20260517_abcd1234");
        assertThat(node.get("data").get("action").asText()).isEqualTo("START_PATROL");
    }

    @Test
    @DisplayName("publishManualControl — manual-control 토픽 + linear_x/angular_z 보존")
    void publishManualControl_setsTopicHeader() throws Exception {
        final ManualControlEnvelope env = new ManualControlEnvelope(
                "msg_20260517_aaaa1111",
                "manual_control",
                "turtle_small_001",
                OffsetDateTime.parse("2026-05-17T15:00:00+09:00"),
                "cmd_20260517_aaaa1111",
                Map.of("linear_x", 0.5, "angular_z", 0.1)
        );

        sut.publishManualControl("turtle_small_001", env);

        final ArgumentCaptor<Message<?>> captor = ArgumentCaptor.forClass(Message.class);
        verify(outboundChannel).send(captor.capture());
        final Message<?> message = captor.getValue();

        assertThat(message.getHeaders().get(MqttHeaders.TOPIC))
                .isEqualTo("eco-turtle/robots/turtle_small_001/manual-control");

        final String json = (String) message.getPayload();
        final ObjectNode node = (ObjectNode) objectMapper.readTree(json);
        assertThat(node.get("data").get("linear_x").asDouble()).isEqualTo(0.5);
        assertThat(node.get("data").get("angular_z").asDouble()).isEqualTo(0.1);
    }
}
