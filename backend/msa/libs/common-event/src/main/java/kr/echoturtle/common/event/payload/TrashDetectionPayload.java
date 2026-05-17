package kr.echoturtle.common.event.payload;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * IoT robot MQTT {@code robot/{deviceId}/trash} 토픽 수신 JSON payload wire contract.
 *
 * <p>MQTT envelope 의 {@code data} 필드를 역직렬화하는 강타입 record 이다.
 * {@code class_id} 를 source of truth 로 두고 {@code class_name} 은 전환 기간에만 선택적으로 수용한다.
 * class_id ↔ class_name 의 정합성 위반은 {@link TrashDetectionValidationResult} 를 통해 타입으로 표현한다.</p>
 *
 * <p>record 를 채택하는 이유: DTO/Projection 에 record 우선 (coding-standards Records &amp; Sealed 규칙).</p>
 *
 * @param trashId       쓰레기 식별자 — 64자 이내 영숫자/언더스코어/하이픈 (IoT 발행, dedup key)
 * @param classId       쓰레기 분류 코드 (0~8, {@link TrashClass} 참조)
 * @param className     쓰레기 분류 이름 (선택, 미제공 시 null)
 * @param position      3D 위치 정보 (필수)
 * @param size          3D 크기 정보 (선택)
 * @param status        검출 상태 (예: "detected", "tracked", "lost")
 * @param assignedRobot 담당 로봇 이름 (선택)
 * @param observedAt    IoT 관측 시각 (ISO 8601 with timezone)
 * @param timeOffsetMs  시각 보정 오프셋 ms (선택)
 * @param confidence    검출 신뢰도 (0.0~1.0)
 * @param imageUrl      감지 당시 캡처 이미지 URL (선택)
 * @since 2026-05-17
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TrashDetectionPayload(

        @JsonProperty("trash_id")
        @NotBlank
        @Size(max = 64)
        @Pattern(regexp = "^[a-zA-Z0-9_-]{1,64}$")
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
) {

    /**
     * class_id 와 선택 입력된 class_name 의 정합성을 검증한다.
     *
     * <p>class_name 이 null 이면 검증 없이 통과한다. blank 이거나 {@link TrashClass#wireName()} 과
     * 일치하지 않으면 {@link TrashDetectionValidationResult.Failure} 를 반환한다.</p>
     *
     * @return 정합 시 {@link TrashDetectionValidationResult.Valid}, 위반 시 {@link TrashDetectionValidationResult.Failure}
     * @since 2026-05-17
     */
    public TrashDetectionValidationResult validateClassNameConsistency() {
        if (this.className == null) {
            return new TrashDetectionValidationResult.Valid(this);
        }
        if (this.className.isBlank()) {
            return new TrashDetectionValidationResult.Failure(
                    ValidationError.CLASS_ID_NAME_MISMATCH,
                    "class_name must not be blank"
            );
        }
        return TrashClass.fromClassId(this.classId)
                .map(tc -> {
                    if (tc.wireName().equals(this.className)) {
                        return (TrashDetectionValidationResult) new TrashDetectionValidationResult.Valid(this);
                    }
                    return (TrashDetectionValidationResult) new TrashDetectionValidationResult.Failure(
                            ValidationError.CLASS_ID_NAME_MISMATCH,
                            "class_name=" + this.className + " does not match class_id=" + this.classId
                    );
                })
                .orElse(new TrashDetectionValidationResult.Failure(
                        ValidationError.CONSTRAINT_VIOLATION,
                        "unsupported class_id=" + this.classId
                ));
    }

    /**
     * 위치 정보 중첩 payload.
     *
     * @param frameId 좌표 기준 프레임 (예: "map", "odom")
     * @param x       x 축 좌표 (m)
     * @param y       y 축 좌표 (m)
     * @param z       z 축 좌표 (m)
     * @param unit    단위 (항상 "m")
     * @since 2026-05-17
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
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
     * @since 2026-05-17
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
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
