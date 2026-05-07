package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.OffsetDateTime;

/**
 * IoT sensor 토픽({@code turtle/{deviceId}/sensor/in}) 수신 JSON payload DTO.
 *
 * <p>TrashDetection payload schema 에 1:1 매핑된다. IoT 팀 발신 형식은 변경 불가.</p>
 * <p>record 를 채택하는 이유: DTO/Projection 에 record 우선 (coding-standards Records &amp; Sealed 규칙).</p>
 *
 * @param trashId      쓰레기 식별자 (IoT 발행, dedup key)
 * @param classId      쓰레기 분류 코드 (0~999)
 * @param className    쓰레기 분류 이름
 * @param position     3D 위치 정보
 * @param size         3D 크기 정보 (선택)
 * @param status       검출 상태 ("detected", "tracked", "lost")
 * @param assignedRobot 담당 로봇 이름 (선택)
 * @param observedAt   IoT 관측 시각
 * @param timeOffsetMs 시각 보정 오프셋 ms (선택)
 * @param confidence   검출 신뢰도 (0.0~1.0)
 * @since 2026-05
 */
public record TrashDetectionPayload(
        @JsonProperty("trash_id")
        @NotBlank
        @Pattern(regexp = "^trash_\\d{8}_\\d{4,}$")
        String trashId,

        @JsonProperty("class_id")
        @Min(0) @Max(999)
        int classId,

        @JsonProperty("class_name")
        @NotBlank
        String className,

        @NotNull @Valid
        PositionPayload position,

        @Valid
        SizePayload size,

        @NotBlank
        String status,

        @JsonProperty("assigned_robot")
        String assignedRobot,

        @JsonProperty("observed_at")
        @NotNull
        OffsetDateTime observedAt,

        @JsonProperty("time_offset_ms")
        Integer timeOffsetMs,

        @DecimalMin("0.0") @DecimalMax("1.0")
        double confidence
) {

    /**
     * 위치 정보 중첩 payload.
     *
     * @param frameId 좌표 기준 프레임
     * @param x       x 축 좌표 (m)
     * @param y       y 축 좌표 (m)
     * @param z       z 축 좌표 (m)
     * @param unit    단위 (항상 "m")
     * @since 2026-05
     */
    public record PositionPayload(
            @JsonProperty("frame_id")
            @NotBlank
            String frameId,

            double x,
            double y,
            double z,

            @NotBlank
            String unit
    ) {
    }

    /**
     * 크기 정보 중첩 payload.
     *
     * @param dx   x 방향 크기 (m)
     * @param dy   y 방향 크기 (m)
     * @param dz   z 방향 크기 (m)
     * @param unit 단위 (항상 "m")
     * @since 2026-05
     */
    public record SizePayload(
            double dx,
            double dy,
            double dz,
            String unit
    ) {
    }
}
