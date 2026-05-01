package kr.echoturtle.monolithicapp.engagement.dto;

import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;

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
        RaidStatus status,
        OffsetDateTime issuedAt,
        OffsetDateTime expiresAt
) {

    public static HostQrSessionMetaResponse from(final Raid raid) {
        return new HostQrSessionMetaResponse(
                raid.getId(),
                raid.getStatus(),
                raid.getActiveQrIssuedAt(),
                null
        );
    }
}
