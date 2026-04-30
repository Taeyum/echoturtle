package kr.echoturtle.monolithicapp.notification.domain;

import jakarta.persistence.Access;
import jakarta.persistence.AccessType;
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

@Entity
@Table(name = "notification_preferences")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Access(AccessType.FIELD)
public class NotificationPreference {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid")
    private UUID userId;

    @Column(name = "raid_start_enabled", nullable = false)
    private boolean raidStartEnabled;

    @Column(name = "raid_cancelled_enabled", nullable = false)
    private boolean raidCancelledEnabled;

    @Column(name = "participation_approved_enabled", nullable = false)
    private boolean participationApprovedEnabled;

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

    public static NotificationPreference defaults(final UUID userId, final OffsetDateTime now) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(now, "now must not be null");

        final NotificationPreference pref = new NotificationPreference();
        pref.userId = userId;
        pref.raidStartEnabled = true;
        pref.raidCancelledEnabled = true;
        pref.participationApprovedEnabled = true;
        pref.pointsEarnedEnabled = true;
        pref.raidEndEnabled = true;
        pref.webPushEnabled = false;
        pref.createdAt = now;
        pref.updatedAt = now;
        return pref;
    }

    public boolean isRaidStartEnabled() {
        return this.raidStartEnabled;
    }

    public boolean isRaidCancelledEnabled() {
        return this.raidCancelledEnabled;
    }

    public boolean isParticipationApprovedEnabled() {
        return this.participationApprovedEnabled;
    }

    public boolean isPointsEarnedEnabled() {
        return this.pointsEarnedEnabled;
    }

    public boolean isRaidEndEnabled() {
        return this.raidEndEnabled;
    }

    public boolean isWebPushEnabled() {
        return this.webPushEnabled;
    }

    public void changeRaidStartEnabled(final boolean value, final OffsetDateTime now) {
        this.raidStartEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public void changeRaidCancelledEnabled(final boolean value, final OffsetDateTime now) {
        this.raidCancelledEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public void changeParticipationApprovedEnabled(final boolean value, final OffsetDateTime now) {
        this.participationApprovedEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public void changePointsEarnedEnabled(final boolean value, final OffsetDateTime now) {
        this.pointsEarnedEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public void changeRaidEndEnabled(final boolean value, final OffsetDateTime now) {
        this.raidEndEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public void changeWebPushEnabled(final boolean value, final OffsetDateTime now) {
        this.webPushEnabled = value;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public PreferenceSnapshot snapshot() {
        return new PreferenceSnapshot(
                this.raidStartEnabled,
                this.raidCancelledEnabled,
                this.participationApprovedEnabled,
                this.pointsEarnedEnabled,
                this.raidEndEnabled,
                this.webPushEnabled
        );
    }

    public record PreferenceSnapshot(
            boolean raidStart,
            boolean raidCancelled,
            boolean participationApproved,
            boolean pointsEarned,
            boolean raidEnd,
            boolean webPush
    ) {}
}
