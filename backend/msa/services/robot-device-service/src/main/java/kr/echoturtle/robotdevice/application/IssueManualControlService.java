package kr.echoturtle.robotdevice.application;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotdevice.application.port.in.IssueManualControlUseCase;
import kr.echoturtle.robotdevice.domain.ManualControlPayload;
import kr.echoturtle.robotdevice.domain.RobotDeviceErrorCode;
import kr.echoturtle.robotdevice.domain.RobotDeviceTopics;
import kr.echoturtle.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * 수동 제어 명령 발행 애플리케이션 서비스.
 *
 * <p>조이스틱 입력(linear_x, angular_z)을 검증하고 {@link ManualControlPayload} 를
 * CloudEventEnvelope 로 감싸 Outbox 패턴을 통해
 * {@code turtle.robot.manual-control.v1} Kafka 토픽으로 원자적으로 발행한다.
 * 실제 MQTT 전달은 mqtt-bridge-service 가 Kafka 를 소비하여 수행한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class IssueManualControlService implements IssueManualControlUseCase {

    private static final String SOURCE = "/turtle/robot-device-service";
    private static final String AGGREGATE_TYPE = "ManualControl";
    private static final double SPEED_MAX_ABS = 1.0;

    private final RobotDeviceRepository robotDeviceRepository;
    private final OutboxPublisher outboxPublisher;
    private final Clock clock;

    /**
     * 수동 제어 명령을 검증하고 Kafka Outbox 를 통해 비동기 발행한다.
     *
     * <p>로봇 존재 여부 확인 → 속도 값 범위 검증 → Outbox 삽입(트랜잭션 동일 범위) 순서로 처리한다.
     * 속도 값 범위 검증은 Bean Validation(@DecimalMin/@DecimalMax)으로 컨트롤러에서
     * 먼저 수행되지만, 서비스 레이어에서도 Fail Fast 원칙에 따라 재검증한다.</p>
     *
     * @param command 수동 제어 명령 (robotId, linearX, angularZ)
     * @return 발행 수락 결과 (commandId, status=ACCEPTED)
     * @throws BusinessException 로봇을 찾을 수 없는 경우, 속도 값이 범위를 초과한 경우
     * @throws IllegalArgumentException command 가 null 이거나 robotId 가 공백인 경우
     * @since 2026-05-19
     */
    @Override
    @Transactional
    public IssueManualControlResult issue(final IssueManualControlCommand command) {
        Assert.notNull(command, "command 는 null 일 수 없습니다");
        Assert.hasText(command.robotId(), "robotId 는 필수입니다");
        validateSpeed("linear_x", command.linearX());
        validateSpeed("angular_z", command.angularZ());

        this.robotDeviceRepository.findByRobotCode(command.robotId())
                .orElseThrow(() -> new BusinessException(RobotDeviceErrorCode.DEVICE_NOT_FOUND));

        final String commandId = UUID.randomUUID().toString();
        final ManualControlPayload payload = new ManualControlPayload(
                command.robotId(),
                command.linearX(),
                command.angularZ()
        );

        this.outboxPublisher.publish(
                AGGREGATE_TYPE,
                commandId,
                RobotDeviceTopics.ROBOT_MANUAL_CONTROL_V1,
                CloudEventEnvelope.of(
                        commandId,
                        SOURCE,
                        RobotDeviceTopics.ROBOT_MANUAL_CONTROL_V1,
                        OffsetDateTime.now(this.clock),
                        payload
                ),
                command.robotId(),
                null,
                null
        );

        log.info("수동 제어 명령 발행 수락: commandId={}, robotId={}, linearX={}, angularZ={}",
                commandId, command.robotId(), command.linearX(), command.angularZ());

        return new IssueManualControlResult(commandId, "ACCEPTED");
    }

    private static void validateSpeed(final String field, final double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new BusinessException(RobotDeviceErrorCode.INVALID_SPEED_VALUE,
                    field + " 는 유한한 숫자여야 합니다");
        }
        if (Math.abs(value) > SPEED_MAX_ABS) {
            throw new BusinessException(RobotDeviceErrorCode.INVALID_SPEED_VALUE,
                    field + " 는 [-1.0, 1.0] 범위여야 합니다 — 입력=" + value);
        }
    }
}
