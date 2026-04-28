package kr.echoturtle.monolithicapp.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * 사용자 알림 토글 설정 엔티티 — {@code notification_preferences} 테이블에 매핑된다.
 *
 * <p>PK는 userId(UUID)이며 users 테이블과 1:1 관계이다.
 * 신규 사용자의 기본값은 {@link #defaults(UUID, OffsetDateTime)}로 생성한다.
 * 각 토글 변경 메서드는 updatedAt을 갱신한다.</p>
 *
 * <p>의존 방향 원칙: 본 클래스는 application.dto를 import하지 않는다.</p>
 *
 * @since 2026-04-28
 */
@Entity
@Table(name = "notification_preferences")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationPreference {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid")
    private UUID userId;

    @Column(name = "raid_start_enabled", nullable = false)
    private boolean raidStartEnabled;

    @Column(name = "points_earned_enabled", nullable = false)
    private boolean pointsEarnedEnabled;

    @Column(name = "raid_end_enabled", nullable = false)
    private boolean raidEndEnabled;

    @Column(name = "web_push_enabled", nullable = false)
    private boolean webPushEnabled;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 기본값으로 설정된 알림 토글 엔티티를 생성한다.
     *
     * <p>기본값: raidStart=true, pointsEarned=true, raidEnd=true, webPush=false.</p>
     *
     * @param userId 사용자 ID
     * @param now    생성/수정 시각
     * @return 기본값으로 초기화된 NotificationPreference 인스턴스
     * @since 2026-04-28
     */
    public static NotificationPreference defaults(final UUID userId, final OffsetDateTime now) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(now, "now must not be null");
        final NotificationPreference pref = new NotificationPreference();
        pref.userId = userId;
        pref.raidStartEnabled = true;
        pref.pointsEarnedEnabled = true;
        pref.raidEndEnabled = true;
        pref.webPushEnabled = false;
        pref.createdAt = now;
        pref.updatedAt = now;
        return pref;
    }

    /**
     * 레이드 시작 알림 수신 여부를 변경한다.
     *
     * @param value 변경할 값
     * @param now   변경 시각
     * @since 2026-04-28
     */
    public void changeRaidStartEnabled(final boolean value, final OffsetDateTime now) {
        this.raidStartEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    /**
     * 포인트 적립 알림 수신 여부를 변경한다.
     *
     * @param value 변경할 값
     * @param now   변경 시각
     * @since 2026-04-28
     */
    public void changePointsEarnedEnabled(final boolean value, final OffsetDateTime now) {
        this.pointsEarnedEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    /**
     * 레이드 종료 알림 수신 여부를 변경한다.
     *
     * @param value 변경할 값
     * @param now   변경 시각
     * @since 2026-04-28
     */
    public void changeRaidEndEnabled(final boolean value, final OffsetDateTime now) {
        this.raidEndEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    /**
     * 웹 푸시 알림 수신 여부를 변경한다.
     *
     * @param value 변경할 값
     * @param now   변경 시각
     * @since 2026-04-28
     */
    public void changeWebPushEnabled(final boolean value, final OffsetDateTime now) {
        this.webPushEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    /**
     * 현재 설정값을 불변 스냅샷으로 반환한다.
     *
     * @return 현재 설정 스냅샷
     * @since 2026-04-28
     */
    public PreferenceSnapshot snapshot() {
        return new PreferenceSnapshot(
                this.raidStartEnabled,
                this.pointsEarnedEnabled,
                this.raidEndEnabled,
                this.webPushEnabled
        );
    }

    /**
     * 알림 토글 설정 스냅샷 — 구조 비교 및 로그 출력에 사용한다.
     *
     * @param raidStart     레이드 시작 알림 수신 여부
     * @param pointsEarned  포인트 적립 알림 수신 여부
     * @param raidEnd       레이드 종료 알림 수신 여부
     * @param webPush       웹 푸시 알림 수신 여부
     * @since 2026-04-28
     */
    public record PreferenceSnapshot(
            boolean raidStart,
            boolean pointsEarned,
            boolean raidEnd,
            boolean webPush
    ) {}
}
