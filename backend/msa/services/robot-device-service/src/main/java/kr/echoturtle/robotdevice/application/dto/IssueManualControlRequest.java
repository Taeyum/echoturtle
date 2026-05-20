package kr.echoturtle.robotdevice.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * {@code POST /api/v1/iot/robots/{robotId}/manual-control} 요청 본문 DTO.
 *
 * <p>{@code linear_x} 와 {@code angular_z} 모두 {@code [-1.0, 1.0]} 범위를 초과하면
 * 서비스 레이어에서 400 으로 거부한다.</p>
 *
 * @param linearX  선형 속도 (m/s) — 범위 [-1.0, 1.0]
 * @param angularZ 각속도 (rad/s) — 범위 [-1.0, 1.0]
 * @since 2026-05-19
 */
public record IssueManualControlRequest(

        @JsonProperty("linear_x")
        @NotNull(message = "linear_x 는 필수입니다")
        @DecimalMin(value = "-1.0", message = "linear_x 는 -1.0 이상이어야 합니다")
        @DecimalMax(value = "1.0", message = "linear_x 는 1.0 이하여야 합니다")
        Double linearX,

        @JsonProperty("angular_z")
        @NotNull(message = "angular_z 는 필수입니다")
        @DecimalMin(value = "-1.0", message = "angular_z 는 -1.0 이상이어야 합니다")
        @DecimalMax(value = "1.0", message = "angular_z 는 1.0 이하여야 합니다")
        Double angularZ
) {}
