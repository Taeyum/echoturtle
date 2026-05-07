package kr.echoturtle.monolithicapp.iot.domain;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * 명령 확인 응답 도메인 객체 — 서버가 발행한 명령에 대한 IoT 디바이스의 ACK/NACK 응답.
 *
 * <p>모놀리식 단계에서 명령 발신은 미구현이므로 ACK 수신만 처리한다.
 * 수신된 ACK 는 파이프라인 검증 및 로깅 목적으로 이벤트로 변환된다.</p>
 *
 * @since 2026-05
 */
public final class CommandAck {

    private final String commandId;
    private final String deviceId;
    private final String result;
    private final String reason;
    private final OffsetDateTime observedAt;

    /**
     * 모든 필드를 지정하여 CommandAck 인스턴스를 생성한다.
     *
     * @param commandId  서버가 발행한 명령 식별자 (UUIDv7, dedup key)
     * @param deviceId   IoT 디바이스 식별자
     * @param result     응답 결과 ("ACK", "NACK", "TIMEOUT")
     * @param reason     응답 상세 사유 (nullable)
     * @param observedAt IoT 디바이스 응답 시각
     * @since 2026-05
     */
    public CommandAck(
            final String commandId,
            final String deviceId,
            final String result,
            final String reason,
            final OffsetDateTime observedAt
    ) {
        this.commandId = Objects.requireNonNull(commandId, "commandId must not be null");
        this.deviceId = Objects.requireNonNull(deviceId, "deviceId must not be null");
        this.result = Objects.requireNonNull(result, "result must not be null");
        this.reason = reason;
        this.observedAt = Objects.requireNonNull(observedAt, "observedAt must not be null");
    }

    /** @return 서버가 발행한 명령 식별자 */
    public String getCommandId() { return this.commandId; }

    /** @return IoT 디바이스 식별자 */
    public String getDeviceId() { return this.deviceId; }

    /** @return 응답 결과 */
    public String getResult() { return this.result; }

    /** @return 응답 상세 사유 (null 가능) */
    public String getReason() { return this.reason; }

    /** @return IoT 디바이스 응답 시각 */
    public OffsetDateTime getObservedAt() { return this.observedAt; }
}
