package kr.echoturtle.common.event.envelope;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * 하드웨어팀이 정의한 공통 MQTT JSON envelope wire contract.
 *
 * <p>로봇·쓰레기통 채널의 모든 메시지 타입(trash_detected, robot_status, bin_status 등)이
 * 공유하는 외부 계약을 정의한다. 분기는 토픽 + {@code type} 필드로 수행한다.</p>
 *
 * <p>{@code robot_id}, {@code robot_name}, {@code bin_id}, {@code command_id} 는 메시지 타입에
 * 따라 선택적으로 포함되는 envelope 레벨 장치 식별자이다. {@code data} 는 타입별 본문이며
 * 원본 JSON object 를 {@link Map}{@code <String, Object>} 로 보존한다.</p>
 *
 * <pre>{@code
 * {
 *   "message_id": "msg_20260513_000201",
 *   "type": "trash_detected",
 *   "robot_id": "turtle_small_001",
 *   "robot_name": "작은 거북이",
 *   "timestamp": "2026-05-13T10:05:30+09:00",
 *   "data": { ... }
 * }
 * }</pre>
 *
 * @param messageId envelope 식별자 — 형식 {@code msg_YYYYMMDD_######}
 * @param type      11종 메시지 타입 (소문자 snake_case)
 * @param robotId   로봇 식별자 (robots 채널 메시지에서만 채워짐, nullable)
 * @param robotName 로봇 표시 이름 (optional, nullable)
 * @param binId     쓰레기통 식별자 (bins 채널 메시지에서만 채워짐, nullable)
 * @param commandId 명령 식별자 (command_result 등에서만 채워짐, nullable)
 * @param timestamp 메시지 생성 시각 (ISO 8601 with timezone)
 * @param data      type 에 종속된 본문 — 원본 JSON object 를 {@code Map<String, Object>} 로 보존
 * @since 2026-05-17
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MqttEnvelope(

        @NotBlank
        @JsonProperty("message_id")
        String messageId,

        @NotBlank
        String type,

        @JsonProperty("robot_id")
        String robotId,

        @JsonProperty("robot_name")
        String robotName,

        @JsonProperty("bin_id")
        String binId,

        @JsonProperty("command_id")
        String commandId,

        @NotNull
        OffsetDateTime timestamp,

        @NotNull
        Map<String, Object> data
) {
}
