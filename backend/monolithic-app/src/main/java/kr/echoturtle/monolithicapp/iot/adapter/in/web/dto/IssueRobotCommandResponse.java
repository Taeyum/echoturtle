package kr.echoturtle.monolithicapp.iot.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 로봇 명령 / 수동제어 발신 응답 본문 (두 endpoint 공유).
 *
 * @param commandId    백엔드가 발급한 command 식별자 (command_result 매칭 키)
 * @param messageId    envelope 의 message_id
 * @param dispatchedAt publish 시각 (ISO 8601)
 * @since 2026-05
 */
public record IssueRobotCommandResponse(
        @JsonProperty("command_id") String commandId,
        @JsonProperty("message_id") String messageId,
        @JsonProperty("dispatched_at") String dispatchedAt
) {
}
