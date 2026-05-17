package kr.echoturtle.mqttbridge.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * 하드웨어팀이 정의한 공통 MQTT JSON envelope.
 *
 * <p>모든 11종 메시지 타입(heartbeat, robot_status, trash_detected, trash_status_update,
 * person_detected, bin_status, bin_event, command_result, error_report, command, manual_control)
 * 은 이 동일한 envelope 구조를 공유한다. 분기는 토픽 + envelope 의 {@code type} 으로 한다.</p>
 *
 * <p>{@code data} 는 타입별로 스키마가 달라지므로 {@link Map}{@code <String, Object>} 로 받아
 * 원본 JSON 구조를 보존한다. 후속 Story 에서 type 별 전용 record 로 역직렬화한다.</p>
 *
 * <pre>{@code
 * {
 *   "message_id": "msg_20260513_000201",
 *   "type": "trash_detected",
 *   "timestamp": "2026-05-13T10:05:30+09:00",
 *   "data": { ... }
 * }
 * }</pre>
 *
 * @param messageId envelope 식별자 — 형식 {@code msg_YYYYMMDD_######}
 * @param type      11종 메시지 타입 (소문자 snake_case)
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

        @NotNull
        OffsetDateTime timestamp,

        @NotNull
        Map<String, Object> data
) {
}
