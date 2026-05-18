package kr.echoturtle.robotdevice.application.port.in;

/**
 * 수동 제어 명령을 로봇에 발행하는 UseCase.
 *
 * <p>조이스틱 입력(linear_x, angular_z)을 검증하고 Kafka Outbox 를 통해
 * MQTT {@code eco-turtle/robots/{robotId}/manual-control} 토픽으로 relay 한다.</p>
 *
 * @since 2026-05-19
 */
public interface IssueManualControlUseCase {

    /**
     * 수동 제어 명령을 발행하고 결과를 반환한다.
     *
     * @param command 수동 제어 명령 (robotId, linearX, angularZ)
     * @return 발행 수락 결과 (commandId, status)
     * @throws kr.echoturtle.common.web.BusinessException 로봇을 찾을 수 없는 경우, 속도 값이 범위를 초과한 경우
     * @since 2026-05-19
     */
    IssueManualControlResult issue(IssueManualControlCommand command);

    /**
     * 수동 제어 명령 입력 모델.
     *
     * @param robotId  대상 로봇 식별자 (TURTLE-NNN 형식)
     * @param linearX  선형 속도 (m/s) — 범위 [-1.0, 1.0]
     * @param angularZ 각속도 (rad/s) — 범위 [-1.0, 1.0]
     * @since 2026-05-19
     */
    record IssueManualControlCommand(
            String robotId,
            double linearX,
            double angularZ
    ) {}

    /**
     * 수동 제어 명령 발행 결과 모델.
     *
     * @param commandId   발행된 명령의 고유 식별자
     * @param status      처리 상태 (항상 {@code "ACCEPTED"})
     * @since 2026-05-19
     */
    record IssueManualControlResult(
            String commandId,
            String status
    ) {}
}
