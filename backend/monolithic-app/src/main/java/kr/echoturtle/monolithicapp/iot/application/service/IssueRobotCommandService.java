package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto.CommandEnvelope;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueRobotCommandUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotCommandPublisher;
import kr.echoturtle.monolithicapp.iot.domain.vo.RobotCommandAction;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * {@link IssueRobotCommandUseCase} 구현.
 *
 * <p>action 별 envelope.data 필수 필드를 검증한 뒤 command_id / message_id 를 발급하고
 * {@link RobotCommandPublisher} 로 publish. 명세 10종 action 만 허용 (그 외 reject).</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IssueRobotCommandService implements IssueRobotCommandUseCase {

    private static final String ENVELOPE_TYPE = "command";
    private static final DateTimeFormatter DATE_COMPACT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final RobotCommandPublisher publisher;
    private final UuidV7Generator uuidV7Generator;
    private final Clock clock;

    @Override
    public IssueRobotCommandResult issue(final IssueRobotCommandCommand input) {
        Objects.requireNonNull(input, "command 는 필수입니다");
        validateRobotId(input.robotId());

        final RobotCommandAction action = RobotCommandAction.from(input.action())
                .orElseThrow(() -> new BusinessException(IotErrorCode.ROBOT_COMMAND_REQUEST_INVALID,
                        "지원하지 않는 action — 입력=" + input.action()));

        final Map<String, Object> data = input.data() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(input.data());
        validateRequiredFields(action, data);
        // envelope.data.action 은 명세상 필수 — 호출자가 누락해도 강제 주입
        data.put("action", action.name());

        final OffsetDateTime now = OffsetDateTime.now(this.clock);
        final String compactDate = DATE_COMPACT.format(now);
        final String suffix = uuidHex(this.uuidV7Generator.next().toString());
        final String commandId = "cmd_" + compactDate + "_" + suffix;
        final String messageId = "msg_" + compactDate + "_" + suffix;

        final CommandEnvelope envelope = new CommandEnvelope(
                messageId,
                ENVELOPE_TYPE,
                input.robotId(),
                input.robotName(),
                now,
                commandId,
                data
        );

        log.info("iot.command.issue robotId={} action={} commandId={} reason={}",
                input.robotId(), action.name(), commandId, input.reason());

        this.publisher.publishCommand(input.robotId(), envelope);

        return new IssueRobotCommandResult(commandId, messageId, now.toString());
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

    private static void validateRequiredFields(final RobotCommandAction action, final Map<String, Object> data) {
        for (final String key : action.requiredFields()) {
            final Object v = data.get(key);
            if (v == null || (v instanceof String s && s.isBlank())) {
                throw new BusinessException(IotErrorCode.ROBOT_COMMAND_REQUIRED_FIELD_MISSING,
                        "action=" + action.name() + " 에 필수 필드 누락: " + key);
            }
        }
    }

    private static String uuidHex(final String uuidStr) {
        // UUIDv7 전체 (dash 제거 32 hex chars). ms-timestamp 12자 + 랜덤 20자
        // → 같은 ms 안 다중 호출에서도 충돌 확률 무시 가능 수준
        return uuidStr.replace("-", "");
    }
}
