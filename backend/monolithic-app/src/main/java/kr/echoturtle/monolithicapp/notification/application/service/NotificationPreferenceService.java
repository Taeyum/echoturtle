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

    /**
     * 사용자의 알림 수신 설정을 조회한다.
     *
     * <p>설정 row가 없으면 기본값 row를 생성한 뒤 반환한다.
     * ON CONFLICT DO NOTHING 보장으로 동시 호출 시에도 1건만 삽입된다.
     * insertDefaultIfAbsent 이후 findById가 반드시 1건을 반환하므로 orElseThrow는 안전하다.</p>
     *
     * @param userId 조회 대상 사용자 ID
     * @return 알림 수신 설정 뷰
     * @since 2026-04-28
     */
    @Transactional
    public NotificationPreferenceView get(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.preferenceInsertRepository.insertDefaultIfAbsent(userId, now);
        final NotificationPreference preference = this.preferenceRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("failed to load notification preferences: userId=" + userId));
        return NotificationPreferenceView.from(preference);
    }

    /**
     * 사용자의 알림 수신 설정을 부분 변경한다.
     *
     * <p>설정 row가 없으면 기본값 row를 생성한 뒤 변경을 적용한다.
     * ON CONFLICT DO NOTHING 보장으로 동시 호출 시에도 1건만 삽입된다.
     * insertDefaultIfAbsent 이후 findById가 반드시 1건을 반환하므로 orElseThrow는 안전하다.</p>
     *
     * @param userId 변경 대상 사용자 ID
     * @param cmd    변경 필드와 값의 명령 객체
     * @return 변경 후 알림 수신 설정 뷰
     * @since 2026-04-28
     */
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

    /**
     * 레이드 시작 알림 수신 여부를 반환한다.
     *
     * <p>설정 row가 존재하지 않으면 기본값 {@code true}를 반환한다.
     * 활성 트랜잭션이 없는 경우 readOnly 트랜잭션으로 실행된다.
     * 이미 활성 트랜잭션이 있으면 해당 트랜잭션에 참여한다.</p>
     *
     * @param userId 조회 대상 사용자 ID
     * @return 레이드 시작 알림 수신 여부
     * @since 2026-04-28
     */
    public boolean isRaidStartEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isRaidStartEnabled);
    }

    /**
     * 레이드 취소 알림 수신 여부를 반환한다.
     *
     * <p>설정 row가 존재하지 않으면 기본값 {@code true}를 반환한다.
     * 활성 트랜잭션이 없는 경우 readOnly 트랜잭션으로 실행된다.
     * 이미 활성 트랜잭션이 있으면 해당 트랜잭션에 참여한다.</p>
     *
     * @param userId 조회 대상 사용자 ID
     * @return 레이드 취소 알림 수신 여부
     * @since 2026-04-28
     */
    public boolean isRaidCancelledEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isRaidCancelledEnabled);
    }

    /**
     * 참여 승인 알림 수신 여부를 반환한다.
     *
     * <p>설정 row가 존재하지 않으면 기본값 {@code true}를 반환한다.
     * 활성 트랜잭션이 없는 경우 readOnly 트랜잭션으로 실행된다.
     * 이미 활성 트랜잭션이 있으면 해당 트랜잭션에 참여한다.</p>
     *
     * @param userId 조회 대상 사용자 ID
     * @return 참여 승인 알림 수신 여부
     * @since 2026-04-28
     */
    public boolean isParticipationApprovedEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isParticipationApprovedEnabled);
    }

    /**
     * 포인트 적립 알림 수신 여부를 반환한다.
     *
     * <p>설정 row가 존재하지 않으면 기본값 {@code true}를 반환한다.
     * 활성 트랜잭션이 없는 경우 readOnly 트랜잭션으로 실행된다.
     * 이미 활성 트랜잭션이 있으면 해당 트랜잭션에 참여한다.</p>
     *
     * @param userId 조회 대상 사용자 ID
     * @return 포인트 적립 알림 수신 여부
     * @since 2026-04-28
     */
    public boolean isPointsEarnedEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isPointsEarnedEnabled);
    }

    /**
     * 레이드 종료 알림 수신 여부를 반환한다.
     *
     * <p>설정 row가 존재하지 않으면 기본값 {@code true}를 반환한다.
     * 활성 트랜잭션이 없는 경우 readOnly 트랜잭션으로 실행된다.
     * 이미 활성 트랜잭션이 있으면 해당 트랜잭션에 참여한다.</p>
     *
     * @param userId 조회 대상 사용자 ID
     * @return 레이드 종료 알림 수신 여부
     * @since 2026-04-28
     */
    public boolean isRaidEndEnabled(final UUID userId) {
        return this.findOrDefault(userId, NotificationPreference::isRaidEndEnabled);
    }

    private boolean findOrDefault(
            final UUID userId,
            final java.util.function.Function<NotificationPreference, Boolean> extractor) {
        Objects.requireNonNull(userId, "userId must not be null");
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
