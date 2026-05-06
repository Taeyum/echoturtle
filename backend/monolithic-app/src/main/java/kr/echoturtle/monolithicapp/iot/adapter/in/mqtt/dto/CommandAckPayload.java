package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;

/**
 * IoT ack 토픽({@code turtle/{deviceId}/ack/in}) 수신 JSON payload DTO.
 *
 * <p>CommandAck payload schema 에 대응한다.
 * {@code command_id} 가 dedup key. ACK 수신은 파이프라인 검증 목적으로만 처리한다.</p>
 *
 * @param commandId  서버가 발행한 명령 식별자 (UUIDv7, dedup key)
 * @param robotId    로봇 식별자
 * @param result     응답 결과 ("ACK", "NACK", "TIMEOUT")
 * @param reason     응답 상세 사유 (선택)
 * @param observedAt IoT 응답 시각
 * @since 2026-05
 */
public record CommandAckPayload(
        @JsonProperty("command_id")
        @NotBlank
        String commandId,

        @JsonProperty("robot_id")
        @NotBlank
        String robotId,

        @NotBlank
        String result,

        String reason,

        @JsonProperty("observed_at")
        @NotNull
        OffsetDateTime observedAt
) {
}
