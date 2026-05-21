package kr.echoturtle.chatmedia.infrastructure.projection;

import io.micrometer.core.instrument.MeterRegistry;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermission;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermissionPort;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * 레이드 사진 권한 adapter.
 *
 * <p>projection 을 우선 조회하고 miss 시 engagement 내부 API fallback 을 시도한다. 두 경로 모두 실패하면
 * 사용자 권한 부족이 아니라 의존 서비스 degradation 이므로 503 을 반환한다.</p>
 *
 * @since 2026-05-13
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RaidPhotoPermissionAdapter implements RaidPhotoPermissionPort {

    private final RaidPhotoPermissionProjectionRepository projectionRepository;
    private final EngagementInternalClientAdapter engagementClient;
    private final MeterRegistry meterRegistry;

    @Override
    public RaidPhotoPermission resolve(final UUID raidId, final UUID requesterId, final String requesterRole) {
        final boolean admin = isAdmin(requesterRole);
        final Optional<RaidPhotoPermissionProjection> projection =
                this.projectionRepository.findByRaidIdAndUserId(raidId, requesterId);

        if (projection.isPresent()) {
            final RaidPhotoPermissionProjection p = projection.get();
            this.meterRegistry.counter("chatmedia.permission.source", "source", "projection").increment();
            return new RaidPhotoPermission(raidId, requesterId, p.getHostUserId(), null, p.isParticipant(), admin);
        }

        final Optional<EngagementPermissionSnapshot> snapshot =
                this.engagementClient.findRaidPermission(raidId, requesterId);
        if (snapshot.isPresent()) {
            final EngagementPermissionSnapshot value = snapshot.get();
            this.meterRegistry.counter("chatmedia.permission.source", "source", "http_fallback").increment();
            return new RaidPhotoPermission(raidId, requesterId, value.hostUserId(), null, value.participant(), admin);
        }

        this.meterRegistry.counter("chatmedia.permission.fallback.failed.count").increment();
        log.warn("사진 권한 조회 실패 — raidId={}, requesterId={}", raidId, requesterId);
        throw new BusinessException(ChatMediaErrorCode.PHOTO_PERMISSION_UNAVAILABLE);
    }

    private boolean isAdmin(final String requesterRole) {
        return "ADMIN".equals(requesterRole) || "SUPER_ADMIN".equals(requesterRole);
    }
}
