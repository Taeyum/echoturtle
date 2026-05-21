package kr.echoturtle.monolithicapp.iot.domain.vo;

import jakarta.validation.constraints.NotBlank;

/**
 * 3차원 좌표 값 객체 — 로봇 좌표계 기준 (x, y, z) 단위 미터(m).
 *
 * @param frameId 좌표 기준 프레임 (예: "map", "odom", "base_link")
 * @param x       x 축 좌표 (m)
 * @param y       y 축 좌표 (m)
 * @param z       z 축 좌표 (m)
 * @since 2026-05
 */
public record Position3D(
        @NotBlank String frameId,
        double x,
        double y,
        double z
) {
}
