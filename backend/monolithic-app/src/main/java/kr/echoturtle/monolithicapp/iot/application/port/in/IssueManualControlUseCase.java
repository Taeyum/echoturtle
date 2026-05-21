package kr.echoturtle.monolithicapp.iot.application.port.in;

/**
 * 백엔드 → 잿슨 `manual_control` 발신 UseCase.
 *
 * <p>조이스틱 입력을 MQTT 토픽 {@code eco-turtle/robots/{robotId}/manual-control} 로 publish.
 * 데모 시 50~100Hz 흐름.</p>
 *
 * @since 2026-05
 */
public interface IssueManualControlUseCase {

    IssueManualControlResult issue(IssueManualControlCommand command);

    /**
     * @param robotId  대상 로봇 식별자
     * @param linearX  선형 속도 (m/s) — 명세 -1.0 ~ 1.0
     * @param angularZ 각속도 (rad/s) — 명세 -1.0 ~ 1.0
     */
    record IssueManualControlCommand(
            String robotId,
            double linearX,
            double angularZ
    ) {}

    record IssueManualControlResult(
            String commandId,
            String messageId,
            String dispatchedAt
    ) {}
}
