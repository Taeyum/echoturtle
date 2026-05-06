package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;

/**
 * IoT status 토픽({@code turtle/{deviceId}/status/in}) 수신 JSON payload DTO.
 *
 * <p>RobotStatus payload schema 에 대응한다.
 * retained + LWT. DISCONNECTED state 는 broker 가 keepalive 만료 시 자동 발행한다.</p>
 *
 * @param robotId    로봇 식별자
 * @param state      운영 상태 ("IDLE","MOVING","COLLECTING","CHARGING","ERROR","DISCONNECTED")
 * @param batteryPct 배터리 잔량 0~100 (LWT 시 null 가능)
 * @param observedAt IoT 관측 시각
 * @since 2026-05
 */
public record RobotStatusPayload(
        @JsonProperty("robot_id")
        @NotBlank
        String robotId,

        @NotBlank
        String state,

        @JsonProperty("battery_pct")
        @Min(0) @Max(100)
        Integer batteryPct,

        @JsonProperty("observed_at")
        @NotNull
        OffsetDateTime observedAt
) {
}
