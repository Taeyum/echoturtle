package kr.echoturtle.monolithicapp.engagement.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Host-only active QR session response.
 *
 * @param raidId raid id
 * @param status current raid status
 * @param qrToken active QR token
 * @param issuedAt issue time
 * @param expiresAt token expiry time
 * @since 2026-04-29
 */
public record HostQrSessionResponse(
        UUID raidId,
        String status,
        String qrToken,
        OffsetDateTime issuedAt,
        OffsetDateTime expiresAt
) {
}
