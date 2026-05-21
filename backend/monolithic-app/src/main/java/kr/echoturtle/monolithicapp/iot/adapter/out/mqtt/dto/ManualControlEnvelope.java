package kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * 백엔드 → 잿슨 `manual_control` MQTT envelope 직렬화 DTO.
 *
 * <p>하드웨어팀 명세 (`hw_api/messages/message_schema.md` 6.5) 와 1:1.
 * 토픽 `eco-turtle/robots/{robot_id}/manual-control` 로 publish.
 * 데모 시 조이스틱 입력을 50~100Hz 정도 흘리는 용도. retained X.</p>
 *
 * <pre>{@code
 * {
 *   "message_id":"msg_20260517_000401",
 *   "type":"manual_control",
 *   "robot_id":"turtle_small_001",
 *   "timestamp":"2026-05-17T15:00:00+09:00",
 *   "command_id":"cmd_20260517_0002",
 *   "data":{"linear_x":0.5,"angular_z":0.1}
 * }
 * }</pre>
 *
 * @param messageId envelope 식별자
 * @param type      고정 "manual_control"
 * @param robotId   대상 로봇 식별자
 * @param timestamp publish 시각
 * @param commandId 명령 식별자
 * @param data      `linear_x`, `angular_z` 등 조이스틱 입력
 * @since 2026-05
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ManualControlEnvelope(
        @JsonProperty("message_id") String messageId,
        String type,
        @JsonProperty("robot_id") String robotId,
        OffsetDateTime timestamp,
        @JsonProperty("command_id") String commandId,
        Map<String, Object> data
) {
}
