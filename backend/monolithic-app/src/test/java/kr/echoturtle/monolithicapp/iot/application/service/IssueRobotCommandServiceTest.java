package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto.CommandEnvelope;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueRobotCommandUseCase.IssueRobotCommandCommand;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueRobotCommandUseCase.IssueRobotCommandResult;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotCommandPublisher;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("IssueRobotCommandService")
class IssueRobotCommandServiceTest {

    @Mock
    private RobotCommandPublisher publisher;
    @Mock
    private UuidV7Generator uuidGen;

    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-05-17T15:00:00Z"), ZoneId.of("Asia/Seoul"));
    private IssueRobotCommandService sut;

    @BeforeEach
    void setUp() {
        this.sut = new IssueRobotCommandService(publisher, uuidGen, fixedClock);
    }

    @Test
    @DisplayName("START_PATROL — data 없이 정상 publish, envelope 필드 다 채워짐")
    void issue_startPatrol_happy() {
        when(uuidGen.next()).thenReturn(UUID.fromString("019e347d-8cb7-7458-af18-d5e8941f90a9"));

        final IssueRobotCommandResult result = sut.issue(new IssueRobotCommandCommand(
                "turtle_small_001", "작은 거북이", "START_PATROL", null, "demo"));

        assertThat(result.commandId()).startsWith("cmd_");
        assertThat(result.messageId()).startsWith("msg_");

        final ArgumentCaptor<CommandEnvelope> captor = ArgumentCaptor.forClass(CommandEnvelope.class);
        verify(publisher).publishCommand(org.mockito.ArgumentMatchers.eq("turtle_small_001"), captor.capture());
        final CommandEnvelope env = captor.getValue();
        assertThat(env.type()).isEqualTo("command");
        assertThat(env.robotId()).isEqualTo("turtle_small_001");
        assertThat(env.robotName()).isEqualTo("작은 거북이");
        assertThat(env.commandId()).isEqualTo(result.commandId());
        assertThat(env.data()).containsEntry("action", "START_PATROL");
    }

    @Test
    @DisplayName("EXPRESS — 필수 필드 expression 있을 때 정상 publish")
    void issue_express_happy() {
        when(uuidGen.next()).thenReturn(UUID.randomUUID());

        final Map<String, Object> data = new HashMap<>();
        data.put("expression", "HAPPY");

        sut.issue(new IssueRobotCommandCommand("r1", null, "EXPRESS", data, null));

        verify(publisher).publishCommand(org.mockito.ArgumentMatchers.eq("r1"), org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("EXPRESS — expression 누락 시 IOT_009")
    void issue_express_missingExpression() {
        final Map<String, Object> data = new HashMap<>();

        assertThatThrownBy(() -> sut.issue(
                new IssueRobotCommandCommand("r1", null, "EXPRESS", data, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.ROBOT_COMMAND_REQUIRED_FIELD_MISSING);

        verify(publisher, never()).publishCommand(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("CLEAN_TRASH — 제거된 action 이라 IOT_008 (미지원)")
    void issue_cleanTrash_removed() {
        final Map<String, Object> data = new HashMap<>();
        data.put("trash_id", "trash_0001");

        assertThatThrownBy(() -> sut.issue(
                new IssueRobotCommandCommand("r1", null, "CLEAN_TRASH", data, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.ROBOT_COMMAND_REQUEST_INVALID);

        verify(publisher, never()).publishCommand(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("SPEAK — text 가 빈 문자열이면 IOT_009")
    void issue_speak_blankText() {
        final Map<String, Object> data = new HashMap<>();
        data.put("text", "  ");

        assertThatThrownBy(() -> sut.issue(
                new IssueRobotCommandCommand("r1", null, "SPEAK", data, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.ROBOT_COMMAND_REQUIRED_FIELD_MISSING);
    }

    @Test
    @DisplayName("미지원 action 은 IOT_008")
    void issue_unsupportedAction() {
        assertThatThrownBy(() -> sut.issue(
                new IssueRobotCommandCommand("r1", null, "DANCE", null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.ROBOT_COMMAND_REQUEST_INVALID);
    }

    @Test
    @DisplayName("robotId 검증 — 빈 문자열 / 특수문자 거부")
    void issue_invalidRobotId() {
        assertThatThrownBy(() -> sut.issue(
                new IssueRobotCommandCommand("", null, "START_PATROL", null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.ROBOT_COMMAND_REQUEST_INVALID);

        assertThatThrownBy(() -> sut.issue(
                new IssueRobotCommandCommand("turtle/../etc", null, "START_PATROL", null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.ROBOT_COMMAND_REQUEST_INVALID);
    }

    @Test
    @DisplayName("data 가 null 이어도 action 키 자동 주입")
    void issue_dataIsNull_actionKeyInjected() {
        when(uuidGen.next()).thenReturn(UUID.randomUUID());

        sut.issue(new IssueRobotCommandCommand("r1", null, "STOP", null, null));

        final ArgumentCaptor<CommandEnvelope> captor = ArgumentCaptor.forClass(CommandEnvelope.class);
        verify(publisher).publishCommand(org.mockito.ArgumentMatchers.eq("r1"), captor.capture());
        assertThat(captor.getValue().data()).containsEntry("action", "STOP");
    }
}
