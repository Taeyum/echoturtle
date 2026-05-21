package kr.echoturtle.engagement.application.dto;

import java.time.Instant;

/**
 * 호스트 QR 세션 메타 정보 응답 record — raw 토큰을 포함하지 않는다.
 *
 * <p>GET /api/v1/raids/{raidId}/host-qr 에서 현재 활성 QR 세션의 URL 과 만료 시각만 반환한다.
 * raw 토큰은 이 응답에 포함되지 않으며, 최초 발급({@code POST /{raidId}/activation}) 또는
 * 재발급({@code POST /{raidId}/host-qr/reissue}) 응답에서만 1회 노출된다.</p>
 *
 * @param hostQrUrl QR 코드에 인코딩할 URL payload
 * @param expiresAt QR 세션 만료 시각 (UTC Instant)
 * @since 2026-05-17
 */
public record HostQrSessionMetaResponse(
        String hostQrUrl,
        Instant expiresAt
) {
}
