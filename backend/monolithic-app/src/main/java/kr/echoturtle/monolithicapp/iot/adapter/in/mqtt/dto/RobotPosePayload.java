package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;

/**
 * IoT pose 토픽({@code turtle/{deviceId}/pose/in}) 수신 JSON payload DTO.
 *
 * <p>RobotPose payload schema 에 대응한다. QoS 0 이므로 일부 손실 허용.</p>
 *
 * @param robotId    로봇 식별자
 * @param frameId    좌표 기준 프레임
 * @param x          x 축 좌표 (m)
 * @param y          y 축 좌표 (m)
 * @param z          z 축 좌표 (m)
 * @param yaw        방향각 (rad, 선택)
 * @param observedAt IoT 관측 시각
 * @since 2026-05
 */
public record RobotPosePayload(
        @JsonProperty("robot_id")
        @NotBlank
        String robotId,

        @JsonProperty("frame_id")
        @NotBlank
        String frameId,

        double x,
        double y,
        double z,

        Double yaw,

        @JsonProperty("observed_at")
        @NotNull
        OffsetDateTime observedAt
) {
}
