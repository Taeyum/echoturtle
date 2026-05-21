package kr.echoturtle.robotdevice.application;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.event.iot.RobotCommandAction;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotdevice.application.dto.SendRobotCommandRequest;
import kr.echoturtle.robotdevice.application.dto.SendRobotCommandResponse;
import kr.echoturtle.robotdevice.domain.RobotCommandPayload;
import kr.echoturtle.robotdevice.domain.RobotDeviceErrorCode;
import kr.echoturtle.robotdevice.domain.RobotDeviceTopics;
import kr.echoturtle.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * 관리자 로봇 명령 발행 애플리케이션 서비스.
 *
 * <p>명령 요청을 검증하고 {@link RobotCommandPayload} 를 CloudEventEnvelope 로 감싸
 * Outbox 패턴을 통해 {@code turtle.robot.command.v1} Kafka 토픽으로 원자적으로 발행한다.
 * 실제 MQTT 전달은 mqtt-bridge-service 가 Kafka 를 소비하여 수행한다.</p>
 *
 * <p><b>멱등성</b>: 호출자가 제공한 commandId 를 그대로 사용한다.
 * 동일 commandId 의 중복 Outbox 삽입은 Kafka idempotent producer 로 브로커 레벨에서 중복 방지한다.
 * 추가적인 Redis nonce 기반 클라이언트-사이드 중복 차단은 follow-up scope 로 분리한다.</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AdminRobotCommandService {

    private static final String SOURCE = "/turtle/robot-device-service";
    private static final String AGGREGATE_TYPE = "RobotCommand";

    private final RobotDeviceRepository robotDeviceRepository;
    private final OutboxPublisher outboxPublisher;
    private final Clock clock;

    /**
     * 관리자 명령을 검증하고 Kafka Outbox 를 통해 비동기 발행한다.
     *
     * <p>로봇 존재 여부 확인 → 명령 유형 검증 → 필수 파라미터 검증 →
     * Outbox 삽입(트랜잭션 동일 범위) 순서로 처리한다.</p>
     *
     * @param robotId   대상 로봇 식별자
     * @param commandId 멱등성 키 (호출자가 X-Idempotency-Key 헤더로 제공하거나 컨트롤러가 자동 생성)
     * @param request   명령 요청 DTO
     * @return 수락된 명령 응답 (commandId, robotId, command, status=ACCEPTED)
     * @throws BusinessException 로봇을 찾을 수 없는 경우, 지원하지 않는 명령 유형인 경우, 필수 파라미터 누락 시
     * @since 2026-05-18
     */
    @Transactional
    public SendRobotCommandResponse sendCommand(
            final String robotId,
            final String commandId,
            final SendRobotCommandRequest request
    ) {
        Assert.hasText(robotId, "robotId 는 필수입니다");
        Assert.hasText(commandId, "commandId 는 필수입니다");
        Assert.notNull(request, "request 는 null 일 수 없습니다");

        this.robotDeviceRepository.findByRobotCode(robotId)
                .orElseThrow(() -> new BusinessException(RobotDeviceErrorCode.DEVICE_NOT_FOUND));

        final RobotCommandAction action = RobotCommandAction.from(request.command())
                .orElseThrow(() -> new BusinessException(RobotDeviceErrorCode.UNSUPPORTED_COMMAND));

        final Map<String, Object> params = Optional.ofNullable(request.params())
                .orElse(Collections.emptyMap());

        final List<String> missingFields = action.requiredFields().stream()
                .filter(field -> !params.containsKey(field))
                .toList();
        if (!missingFields.isEmpty()) {
            throw new BusinessException(RobotDeviceErrorCode.MISSING_COMMAND_PARAMS);
        }

        final RobotCommandPayload payload = new RobotCommandPayload(robotId, action.name(), params);

        this.outboxPublisher.publish(
                AGGREGATE_TYPE,
                commandId,
                RobotDeviceTopics.ROBOT_COMMAND_V1,
                CloudEventEnvelope.of(
                        commandId,
                        SOURCE,
                        RobotDeviceTopics.ROBOT_COMMAND_V1,
                        OffsetDateTime.now(this.clock),
                        payload
                ),
                robotId,
                null,
                null
        );

        log.info("로봇 명령 발행 수락: commandId={}, robotId={}, command={}", commandId, robotId, action);
        return SendRobotCommandResponse.accepted(commandId, robotId, action.name());
    }
}
