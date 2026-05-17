package kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * 백엔드 → 잿슨 `command` MQTT envelope 직렬화 DTO.
 *
 * <p>하드웨어팀 명세 (`hw_api/messages/message_schema.md` 6.3) 와 1:1.
 * 토픽 `eco-turtle/robots/{robot_id}/commands` 로 publish.</p>
 *
 * <pre>{@code
 * {
 *   "message_id":"msg_20260517_000301",
 *   "type":"command",
 *   "robot_id":"turtle_small_001",
 *   "robot_name":"작은 거북이",
 *   "timestamp":"2026-05-17T15:00:00+09:00",
 *   "command_id":"cmd_20260517_0001",
 *   "data":{"action":"START_PATROL"}
 * }
 * }</pre>
 *
 * @param messageId envelope 식별자 — `msg_YYYYMMDD_NNNNNN`
 * @param type      고정 "command"
 * @param robotId   대상 로봇 식별자
 * @param robotName 표시 이름 (옵션)
 * @param timestamp publish 시각 (ISO 8601 with timezone)
 * @param commandId 명령 식별자 — `cmd_YYYYMMDD_NNNN` (백엔드 발급, command_result 매칭 키)
 * @param data      action + action 별 추가 필드 (예: trash_id, position, text, expression)
 * @since 2026-05
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CommandEnvelope(
        @JsonProperty("message_id") String messageId,
        String type,
        @JsonProperty("robot_id") String robotId,
        @JsonProperty("robot_name") String robotName,
        OffsetDateTime timestamp,
        @JsonProperty("command_id") String commandId,
        Map<String, Object> data
) {
}
