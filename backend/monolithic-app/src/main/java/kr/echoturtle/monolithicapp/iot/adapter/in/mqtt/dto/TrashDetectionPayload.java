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
import kr.echoturtle.monolithicapp.iot.domain.vo.TrashClass;

import java.time.OffsetDateTime;

/**
 * IoT sensor 토픽({@code turtle/{deviceId}/sensor/in}) 수신 JSON payload DTO.
 *
 * <p>TrashDetection payload schema 에 1:1 매핑된다. {@code class_id} 를 source of truth 로 두고
 * {@code class_name} 은 전환 기간에만 선택적으로 수용한다.</p>
 * <p>record 를 채택하는 이유: DTO/Projection 에 record 우선 (coding-standards Records &amp; Sealed 규칙).</p>
 *
 * @param trashId      쓰레기 식별자 (IoT 발행, dedup key)
 * @param classId      쓰레기 분류 코드 (0~8)
 * @param className    쓰레기 분류 이름 (선택)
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
        @NotNull
        @Min(0) @Max(8)
        Integer classId,

        @JsonProperty("class_name")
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

        @NotNull
        @DecimalMin("0.0") @DecimalMax("1.0")
        Double confidence,

        @JsonProperty("image_url")
        String imageUrl
) implements MqttPayloadContract {

    /**
     * class id 와 선택 입력된 class name 의 정합성 위반 메시지를 반환한다.
     *
     * @return 유효하면 null, 위반이면 메시지
     * @since 2026-05
     */
    @Override
    public String contractViolationMessage() {
        final TrashClass trashClass = TrashClass.fromClassId(this.classId);
        if (this.className == null) {
            return null;
        }
        if (this.className.isBlank()) {
            return "class_name must not be blank";
        }
        if (!trashClass.wireName().equals(this.className)) {
            return "class_name does not match class_id";
        }
        return null;
    }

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

            @NotNull
            Double x,

            @NotNull
            Double y,

            @NotNull
            Double z,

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
            @NotNull
            Double dx,

            @NotNull
            Double dy,

            @NotNull
            Double dz,

            @NotBlank
            String unit
    ) {
    }
}
