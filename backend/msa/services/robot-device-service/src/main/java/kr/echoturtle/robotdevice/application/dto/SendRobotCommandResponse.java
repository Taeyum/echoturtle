package kr.echoturtle.robotdevice.application.dto;

import java.util.UUID;

/**
 * 관리자 로봇 명령 발행 응답 DTO.
 *
 * <p>202 Accepted 응답에 포함되며, 명령이 비동기 처리 대기열(Kafka)에 삽입되었음을 나타낸다.
 * 실제 로봇 수행 여부는 MQTT 업링크 이벤트로 별도 확인한다.</p>
 *
 * @param commandId 이 명령의 고유 식별자 (멱등성 키로 활용)
 * @param robotId   명령 대상 로봇 식별자
 * @param command   발행된 명령 유형
 * @param status    처리 상태 (항상 {@code "ACCEPTED"})
 * @since 2026-05-18
 */
public record SendRobotCommandResponse(
        String commandId,
        String robotId,
        String command,
        String status
) {

    /**
     * 명령이 수락된 상태를 나타내는 상태 상수.
     */
    public static final String STATUS_ACCEPTED = "ACCEPTED";

    /**
     * 명령 발행 수락 응답을 생성한다.
     *
     * @param commandId 명령 고유 식별자
     * @param robotId   대상 로봇 식별자
     * @param command   명령 유형
     * @return 상태가 {@code ACCEPTED} 인 응답 레코드
     */
    public static SendRobotCommandResponse accepted(
            final String commandId,
            final String robotId,
            final String command
    ) {
        return new SendRobotCommandResponse(commandId, robotId, command, STATUS_ACCEPTED);
    }
}
