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

/**
 * 알림 토글 설정 조회·갱신 서비스.
 *
 * <p>사용자의 알림 토글 row가 없으면 lazy insert로 기본값을 생성한 후 조회·갱신을 수행한다.
 * lazy insert는 {@code ON CONFLICT DO NOTHING}으로 동시 호출에 안전하다.</p>
 *
 * @since 2026-04-28
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NotificationPreferenceService {

    private final NotificationPreferenceRepository preferenceRepository;
    private final NotificationPreferenceInsertRepository preferenceInsertRepository;
    private final Clock systemClock;

    /**
     * 사용자의 알림 토글 설정을 조회한다.
     *
     * <p>row가 없으면 기본값 row를 삽입한 후 반환한다.</p>
     *
     * @param userId 사용자 ID
     * @return 알림 토글 설정 응답
     * @since 2026-04-28
     */
    @Transactional
    public NotificationPreferenceView get(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.preferenceInsertRepository.insertDefaultIfAbsent(userId, now);
        final NotificationPreference preference = this.preferenceRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("알림 토글 설정 조회에 실패했습니다: userId=" + userId));
        return NotificationPreferenceView.from(preference);
    }

    /**
     * 사용자의 알림 토글 설정을 부분 갱신한다.
     *
     * <p>row가 없으면 기본값 row를 삽입한 후 갱신한다.</p>
     *
     * @param userId 사용자 ID
     * @param cmd    갱신할 필드와 값의 커맨드
     * @return 갱신된 알림 토글 설정 응답
     * @since 2026-04-28
     */
    @Transactional
    public NotificationPreferenceView patch(final UUID userId, final NotificationPreferencePatchCommand cmd) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(cmd, "cmd must not be null");

        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.preferenceInsertRepository.insertDefaultIfAbsent(userId, now);
        final NotificationPreference preference = this.preferenceRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("알림 토글 설정 조회에 실패했습니다: userId=" + userId));

        final NotificationPreference.PreferenceSnapshot before = preference.snapshot();
        applyPatch(preference, cmd, now);
        this.preferenceRepository.save(preference);
        final NotificationPreference.PreferenceSnapshot after = preference.snapshot();

        log.info("notification.preference.changed userId={} before={} after={} traceId={}",
                userId, before, after, MDC.get("traceId"));

        return NotificationPreferenceView.from(preference);
    }

    /**
     * 사용자의 레이드 종료 알림 수신 여부를 반환한다.
     *
     * <p>preference row가 없으면 기본값(true)을 삽입한 후 반환한다.</p>
     *
     * @param userId 사용자 ID
     * @return 레이드 종료 알림 수신 여부
     * @since 2026-04-28
     */
    @Transactional
    public boolean isRaidEndEnabled(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.preferenceInsertRepository.insertDefaultIfAbsent(userId, now);
        return this.preferenceRepository.findById(userId)
                .map(NotificationPreference::isRaidEndEnabled)
                .orElse(true);
    }

    /**
     * 사용자의 포인트 적립 알림 수신 여부를 반환한다.
     *
     * <p>preference row가 없으면 기본값(true)을 삽입한 후 반환한다.</p>
     *
     * @param userId 사용자 ID
     * @return 포인트 적립 알림 수신 여부
     * @since 2026-04-28
     */
    @Transactional
    public boolean isPointsEarnedEnabled(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.preferenceInsertRepository.insertDefaultIfAbsent(userId, now);
        return this.preferenceRepository.findById(userId)
                .map(NotificationPreference::isPointsEarnedEnabled)
                .orElse(true);
    }

    private void applyPatch(
            final NotificationPreference entity,
            final NotificationPreferencePatchCommand cmd,
            final OffsetDateTime now) {
        for (final Map.Entry<NotificationPreferenceField, Boolean> entry : cmd.changes().entrySet()) {
            final Boolean value = Objects.requireNonNull(entry.getValue(), "변경 값은 null일 수 없습니다");
            switch (entry.getKey()) {
                case RAID_START -> entity.changeRaidStartEnabled(value, now);
                case POINTS_EARNED -> entity.changePointsEarnedEnabled(value, now);
                case RAID_END -> entity.changeRaidEndEnabled(value, now);
                case WEB_PUSH -> entity.changeWebPushEnabled(value, now);
            }
        }
    }
}
