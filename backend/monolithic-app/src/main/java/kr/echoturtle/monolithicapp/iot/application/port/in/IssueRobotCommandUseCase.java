package kr.echoturtle.monolithicapp.iot.application.port.in;

import java.util.Map;

/**
 * 백엔드 → 잿슨 `command` 발신 UseCase.
 *
 * <p>10종 action 중 하나를 envelope 으로 조립해 MQTT 토픽
 * {@code eco-turtle/robots/{robotId}/commands} 로 publish 한다.</p>
 *
 * @since 2026-05
 */
public interface IssueRobotCommandUseCase {

    IssueRobotCommandResult issue(IssueRobotCommandCommand command);

    /**
     * @param robotId   대상 로봇 식별자
     * @param robotName 표시 이름 (옵션)
     * @param action    명세 10종 action 의 이름 — 대문자 snake_case
     * @param data      action 별 추가 필드 (SPEAK 의 text, EXPRESS 의 expression). null 이면 빈 Map
     * @param reason    호출자 메모 (옵션, 로깅용)
     */
    record IssueRobotCommandCommand(
            String robotId,
            String robotName,
            String action,
            Map<String, Object> data,
            String reason
    ) {}

    /** publish 후 반환되는 식별자 + 시각. */
    record IssueRobotCommandResult(
            String commandId,
            String messageId,
            String dispatchedAt
    ) {}
}
