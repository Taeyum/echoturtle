package kr.echoturtle.monolithicapp.iot.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

/**
 * `POST /api/v1/iot/robots/{robotId}/manual-control` 요청 본문.
 *
 * @param linearX  선형 속도 (m/s) — 명세 [-1.0, 1.0]
 * @param angularZ 각속도 (rad/s) — 명세 [-1.0, 1.0]
 * @since 2026-05
 */
public record IssueManualControlRequest(
        @JsonProperty("linear_x") @NotNull Double linearX,
        @JsonProperty("angular_z") @NotNull Double angularZ
) {
}
