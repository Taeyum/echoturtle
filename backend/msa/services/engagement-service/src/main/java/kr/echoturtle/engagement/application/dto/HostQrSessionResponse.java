package kr.echoturtle.engagement.application.dto;

import java.time.Instant;

/**
 * 호스트 QR 세션 활성화 결과를 나타내는 응답 record.
 *
 * <p>raw QR 토큰은 1회 노출 전용이다 — 클라이언트는 이 토큰을 즉시 QR 코드로 렌더링해야 한다.
 * 이후 토큰 재조회는 불가하며, 만료 시 {@code POST /api/v1/raids/{raidId}/activation} 을 재호출해야 한다.</p>
 *
 * <p>{@code hostQrUrl} 은 클라이언트가 바로 QR 이미지를 생성할 수 있도록
 * URL 형태의 payload 를 제공한다.</p>
 *
 * @param qrToken   raw QR 토큰 (1회 노출, 이후 미제공)
 * @param hostQrUrl QR 코드에 인코딩할 URL payload
 * @param expiresAt QR 세션 만료 시각 (UTC Instant)
 * @since 2026-05-17
 */
public record HostQrSessionResponse(
        String qrToken,
        String hostQrUrl,
        Instant expiresAt
) {
}
