package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto.ManualControlEnvelope;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueManualControlUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotCommandPublisher;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * {@link IssueManualControlUseCase} 구현.
 *
 * <p>조이스틱 입력 (linear_x, angular_z) 의 범위를 검증한 뒤 envelope 조립 + publish.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IssueManualControlService implements IssueManualControlUseCase {

    private static final String ENVELOPE_TYPE = "manual_control";
    private static final DateTimeFormatter DATE_COMPACT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final double SPEED_MAX_ABS = 1.0;

    private final RobotCommandPublisher publisher;
    private final UuidV7Generator uuidV7Generator;
    private final Clock clock;

    @Override
    public IssueManualControlResult issue(final IssueManualControlCommand input) {
        Objects.requireNonNull(input, "command 는 필수입니다");
        validateRobotId(input.robotId());
        validateSpeed("linear_x", input.linearX());
        validateSpeed("angular_z", input.angularZ());

        final OffsetDateTime now = OffsetDateTime.now(this.clock);
        final String compactDate = DATE_COMPACT.format(now);
        final String suffix = uuidHex(this.uuidV7Generator.next().toString());
        final String commandId = "cmd_" + compactDate + "_" + suffix;
        final String messageId = "msg_" + compactDate + "_" + suffix;

        final Map<String, Object> data = new LinkedHashMap<>();
        data.put("linear_x", input.linearX());
        data.put("angular_z", input.angularZ());

        final ManualControlEnvelope envelope = new ManualControlEnvelope(
                messageId,
                ENVELOPE_TYPE,
                input.robotId(),
                now,
                commandId,
                data
        );

        log.debug("iot.manual_control.issue robotId={} commandId={} linear_x={} angular_z={}",
                input.robotId(), commandId, input.linearX(), input.angularZ());

        this.publisher.publishManualControl(input.robotId(), envelope);

        return new IssueManualControlResult(commandId, messageId, now.toString());
    }

    private static void validateRobotId(final String robotId) {
        if (robotId == null || robotId.isBlank()) {
            throw new BusinessException(IotErrorCode.ROBOT_COMMAND_REQUEST_INVALID, "robotId 가 비어있습니다");
        }
        for (int i = 0; i < robotId.length(); i++) {
            final char c = robotId.charAt(i);
            final boolean ok =
                    (c >= 'a' && c <= 'z') ||
                    (c >= 'A' && c <= 'Z') ||
                    (c >= '0' && c <= '9') ||
                    c == '-' || c == '_';
            if (!ok) {
                throw new BusinessException(IotErrorCode.ROBOT_COMMAND_REQUEST_INVALID,
                        "robotId 는 [a-zA-Z0-9_-] 만 허용됩니다 — 입력=" + robotId);
            }
        }
    }

    private static void validateSpeed(final String field, final double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new BusinessException(IotErrorCode.ROBOT_COMMAND_REQUEST_INVALID,
                    field + " 는 유한한 숫자여야 합니다");
        }
        if (Math.abs(value) > SPEED_MAX_ABS) {
            throw new BusinessException(IotErrorCode.ROBOT_COMMAND_REQUEST_INVALID,
                    field + " 는 [-1.0, 1.0] 범위여야 합니다 — 입력=" + value);
        }
    }

    private static String uuidHex(final String uuidStr) {
        return uuidStr.replace("-", "");
    }
}
