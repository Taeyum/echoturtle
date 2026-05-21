package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.application.port.NotificationPreferenceQueryPort;
import kr.echoturtle.monolithicapp.notification.domain.NotificationPreference;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.NotificationPreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Web Push 발송 직전 사용자의 알림 선호도를 평가하는 query service.
 *
 * <p>{@code webPushEnabled} 와 알림 type 별 preference 를 발송 직전 시점에 재평가한다.
 * in-app 알림 생성 시점이 아닌 발송 직전의 최신 preference 를 기준으로 삼아 사용자 의사를 우선한다.</p>
 *
 * @since 2026-05-07
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationPreferenceQueryService implements NotificationPreferenceQueryPort {

    private final NotificationPreferenceRepository preferenceRepository;
    private final Clock systemClock;

    /**
     * {@inheritDoc}
     *
     * <p>preference 미존재 시 {@link NotificationPreference#defaults(UUID, OffsetDateTime)} 를 사용하며
     * 기본값 {@code webPushEnabled=false} 로 안전 측 fallback 을 적용한다.</p>
     */
    @Override
    public boolean isWebPushAllowed(final UUID userId, final String type) {
        final NotificationPreference pref = this.preferenceRepository.findById(userId)
                .orElseGet(() -> NotificationPreference.defaults(userId, OffsetDateTime.now(this.systemClock)));
        if (!pref.isWebPushEnabled()) {
            return false;
        }
        return switch (type) {
            case "RAID_START_REMINDER", "RAID_START" -> pref.isRaidStartEnabled();
            case "RAID_END"                          -> pref.isRaidEndEnabled();
            case "RAID_CANCELLED"                    -> pref.isRaidCancelledEnabled();
            case "PARTICIPATION_APPROVED"            -> pref.isParticipationApprovedEnabled();
            case "POINTS_EARNED"                     -> pref.isPointsEarnedEnabled();
            default                                  -> false;
        };
    }
}
