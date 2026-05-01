package kr.echoturtle.monolithicapp.engagement.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Host-only active QR session metadata response without raw QR token.
 *
 * @param raidId raid id
 * @param status current raid status
 * @param issuedAt issue time
 * @param expiresAt token expiry time
 * @since 2026-05-02
 */
public record HostQrSessionMetaResponse(
        UUID raidId,
        String status,
        OffsetDateTime issuedAt,
        OffsetDateTime expiresAt
) {
}
