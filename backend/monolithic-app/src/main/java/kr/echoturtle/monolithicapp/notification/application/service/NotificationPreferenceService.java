package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferenceField;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferencePatchCommand;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferenceView;
import kr.echoturtle.monolithicapp.notification.domain.NotificationPreference;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.NotificationPreferenceInsertRepository;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.NotificationPreferenceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NotificationPreferenceService {

    private final NotificationPreferenceRepository preferenceRepository;
    private final NotificationPreferenceInsertRepository preferenceInsertRepository;
    private final Clock systemClock;

    @Transactional
    public NotificationPreferenceView get(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.preferenceInsertRepository.insertDefaultIfAbsent(userId, now);
        final NotificationPreference preference = this.preferenceRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("failed to load notification preferences: userId=" + userId));
        return NotificationPreferenceView.from(preference);
    }

    @Transactional
    public NotificationPreferenceView patch(final UUID userId, final NotificationPreferencePatchCommand cmd) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(cmd, "cmd must not be null");

        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.preferenceInsertRepository.insertDefaultIfAbsent(userId, now);
        final NotificationPreference preference = this.preferenceRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("failed to load notification preferences: userId=" + userId));

        final NotificationPreference.PreferenceSnapshot before = preference.snapshot();
        applyPatch(preference, cmd, now);
        this.preferenceRepository.save(preference);
        final NotificationPreference.PreferenceSnapshot after = preference.snapshot();

        log.info("notification.preference.changed userId={} before={} after={} traceId={}",
                userId, before, after, MDC.get("traceId"));

        return NotificationPreferenceView.from(preference);
    }

    @Transactional
    public boolean isRaidStartEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isRaidStartEnabled);
    }

    @Transactional
    public boolean isRaidCancelledEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isRaidCancelledEnabled);
    }

    @Transactional
    public boolean isParticipationApprovedEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isParticipationApprovedEnabled);
    }

    @Transactional
    public boolean isPointsEarnedEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isPointsEarnedEnabled);
    }

    @Transactional
    public boolean isRaidEndEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isRaidEndEnabled);
    }

    private boolean findOrDefault(
            final UUID userId,
            final java.util.function.Function<NotificationPreference, Boolean> extractor) {
        Objects.requireNonNull(userId, "userId must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.preferenceInsertRepository.insertDefaultIfAbsent(userId, now);
        return this.preferenceRepository.findById(userId)
                .map(extractor)
                .orElse(true);
    }

    private void applyPatch(
            final NotificationPreference entity,
            final NotificationPreferencePatchCommand cmd,
            final OffsetDateTime now) {
        for (final Map.Entry<NotificationPreferenceField, Boolean> entry : cmd.changes().entrySet()) {
            final Boolean value = Objects.requireNonNull(entry.getValue(), "patch value must not be null");
            switch (entry.getKey()) {
                case RAID_START -> entity.changeRaidStartEnabled(value, now);
                case RAID_CANCELLED -> entity.changeRaidCancelledEnabled(value, now);
                case PARTICIPATION_APPROVED -> entity.changeParticipationApprovedEnabled(value, now);
                case POINTS_EARNED -> entity.changePointsEarnedEnabled(value, now);
                case RAID_END -> entity.changeRaidEndEnabled(value, now);
                case WEB_PUSH -> entity.changeWebPushEnabled(value, now);
            }
        }
    }
}
