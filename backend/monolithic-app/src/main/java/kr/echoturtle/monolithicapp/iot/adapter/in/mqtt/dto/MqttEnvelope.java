package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto;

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
 * <p>실제 envelope 에는 {@code robot_id}, {@code robot_name}, {@code bin_id}, {@code command_id} 등
 * 장치 식별자가 type 에 따라 가변적으로 함께 올라온다. 이번 파일럿(raw 적재) 단계에서는
 * 이들을 individual field 로 디코드하지 않고 unknown 으로 허용한다.</p>
 *
 * <p>{@code data} 는 타입별로 스키마가 달라지므로 {@link Map}{@code <String, Object>} 로 받아
 * 원본 JSON 구조를 보존한다. Jackson 은 JSON object 를 {@link java.util.LinkedHashMap} 으로,
 * 중첩 객체/배열도 재귀적으로 Map/List 로 자동 변환한다. Spring Data MongoDB 는 Map 을
 * nested BSON document 로 그대로 저장하므로 Jackson 의 내부 표현({@code _children}, {@code _value} 등)
 * 이 Mongo 문서에 노출되지 않는다.</p>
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
 * @param robotId   로봇 식별자 (robots 채널 메시지에서만 채워짐 — 명세 envelope 레벨)
 * @param robotName 로봇 표시 이름 (옵션)
 * @param binId     쓰레기통 식별자 (bins 채널 메시지에서만 채워짐)
 * @param commandId 명령 식별자 (command_result 등에서만 채워짐)
 * @param timestamp 메시지 생성 시각 (ISO 8601 with timezone)
 * @param data      type 에 종속된 본문 — 원본 JSON object 를 {@code Map<String, Object>} 로 보존
 * @since 2026-05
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
