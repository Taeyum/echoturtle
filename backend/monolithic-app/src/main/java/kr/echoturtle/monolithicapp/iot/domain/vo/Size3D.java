package kr.echoturtle.monolithicapp.iot.domain.vo;

/**
 * 3차원 크기 값 객체 — 쓰레기 물체의 바운딩 박스 크기 (단위 미터).
 *
 * @param dx x 방향 크기 (m)
 * @param dy y 방향 크기 (m)
 * @param dz z 방향 크기 (m)
 * @since 2026-05
 */
public record Size3D(
        double dx,
        double dy,
        double dz
) {
}
