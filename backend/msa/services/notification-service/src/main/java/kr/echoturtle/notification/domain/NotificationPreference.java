package kr.echoturtle.notification.domain;

import jakarta.persistence.Access;
import jakarta.persistence.AccessType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * 사용자별 알림 수신 환경설정 엔티티.
 *
 * <p>user_id 당 1 row 를 {@code UNIQUE(user_id)} 제약으로 보장한다.
 * 최초 접근 시 {@link #defaults(UUID, UUID, OffsetDateTime)} factory 로 기본값 row 를 생성한다.</p>
 *
 * <p>6개 boolean 토글의 변경은 {@link PatchCommand} 를 통해 일괄 적용한다.
 * null 값이 포함된 PatchCommand 를 전달하면 {@link NullPointerException} 을 던진다.</p>
 *
 * @since 2026-05-17
 */
@Entity
@Table(name = "notification_preferences", schema = "notification_core")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Access(AccessType.FIELD)
public class NotificationPreference {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", columnDefinition = "uuid")
    private UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid", nullable = false)
    private UUID userId;

    @Column(name = "raid_notification_enabled", nullable = false)
    private boolean raidNotificationEnabled;

    @Column(name = "pickup_notification_enabled", nullable = false)
    private boolean pickupNotificationEnabled;

    @Column(name = "report_notification_enabled", nullable = false)
    private boolean reportNotificationEnabled;

    @Column(name = "system_notification_enabled", nullable = false)
    private boolean systemNotificationEnabled;

    @Column(name = "marketing_enabled", nullable = false)
    private boolean marketingEnabled;

    @Column(name = "push_notification_enabled", nullable = false)
    private boolean pushNotificationEnabled;

    @Version
    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 기본값이 적용된 신규 환경설정 엔티티를 생성한다.
     *
     * <p>기본 정책: raid/pickup/report/system/push = true, marketing = false.</p>
     *
     * @param id     환경설정 ID (UUIDv7)
     * @param userId 사용자 ID
     * @param now    생성 기준 시각
     * @return 기본값으로 초기화된 NotificationPreference 엔티티
     * @since 2026-05-17
     */
    public static NotificationPreference defaults(
            final UUID id,
            final UUID userId,
            final OffsetDateTime now) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(now, "now must not be null");

        final NotificationPreference entity = new NotificationPreference();
        entity.id = id;
        entity.userId = userId;
        entity.raidNotificationEnabled = true;
        entity.pickupNotificationEnabled = true;
        entity.reportNotificationEnabled = true;
        entity.systemNotificationEnabled = true;
        entity.marketingEnabled = false;
        entity.pushNotificationEnabled = true;
        entity.version = 0;
        entity.createdAt = now;
        entity.updatedAt = now;
        return entity;
    }

    /**
     * PatchCommand 에 포함된 필드 변경을 엔티티에 적용한다.
     *
     * <p>변경이 실제로 일어난 경우에만 {@code updatedAt} 을 갱신한다.</p>
     *
     * @param command 변경할 필드와 값을 담은 커맨드
     * @param now     변경 기준 시각
     * @since 2026-05-17
     */
    public void apply(final PatchCommand command, final OffsetDateTime now) {
        Objects.requireNonNull(command, "command must not be null");
        Objects.requireNonNull(now, "now must not be null");

        boolean changed = false;

        if (command.raidNotificationEnabled() != null) {
            this.raidNotificationEnabled = command.raidNotificationEnabled();
            changed = true;
        }
        if (command.pickupNotificationEnabled() != null) {
            this.pickupNotificationEnabled = command.pickupNotificationEnabled();
            changed = true;
        }
        if (command.reportNotificationEnabled() != null) {
            this.reportNotificationEnabled = command.reportNotificationEnabled();
            changed = true;
        }
        if (command.systemNotificationEnabled() != null) {
            this.systemNotificationEnabled = command.systemNotificationEnabled();
            changed = true;
        }
        if (command.marketingEnabled() != null) {
            this.marketingEnabled = command.marketingEnabled();
            changed = true;
        }
        if (command.pushNotificationEnabled() != null) {
            this.pushNotificationEnabled = command.pushNotificationEnabled();
            changed = true;
        }

        if (changed) {
            this.updatedAt = now;
        }
    }

    /**
     * 현재 환경설정 상태의 불변 스냅샷을 반환한다.
     *
     * @return 현재 상태의 스냅샷 record
     * @since 2026-05-17
     */
    public Snapshot snapshot() {
        return new Snapshot(
                this.id,
                this.userId,
                this.raidNotificationEnabled,
                this.pickupNotificationEnabled,
                this.reportNotificationEnabled,
                this.systemNotificationEnabled,
                this.marketingEnabled,
                this.pushNotificationEnabled,
                this.updatedAt
        );
    }

    /**
     * 환경설정 필드 변경 커맨드.
     *
     * <p>null 은 "변경 없음"을 의미한다. 변경할 필드만 non-null 로 설정한다.</p>
     *
     * @param raidNotificationEnabled   레이드 알림; null 이면 유지
     * @param pickupNotificationEnabled 수거 완료 알림; null 이면 유지
     * @param reportNotificationEnabled 리포트 알림; null 이면 유지
     * @param systemNotificationEnabled 시스템 알림; null 이면 유지
     * @param marketingEnabled          마케팅 알림; null 이면 유지
     * @param pushNotificationEnabled   Push 전체 on/off; null 이면 유지
     * @since 2026-05-17
     */
    public record PatchCommand(
            Boolean raidNotificationEnabled,
            Boolean pickupNotificationEnabled,
            Boolean reportNotificationEnabled,
            Boolean systemNotificationEnabled,
            Boolean marketingEnabled,
            Boolean pushNotificationEnabled
    ) {
    }

    /**
     * 환경설정 상태 불변 스냅샷.
     *
     * @param id                        환경설정 ID
     * @param userId                    사용자 ID
     * @param raidNotificationEnabled   레이드 알림 수신 여부
     * @param pickupNotificationEnabled 수거 완료 알림 수신 여부
     * @param reportNotificationEnabled 리포트 알림 수신 여부
     * @param systemNotificationEnabled 시스템 알림 수신 여부
     * @param marketingEnabled          마케팅 알림 수신 여부
     * @param pushNotificationEnabled   Push 전체 on/off
     * @param updatedAt                 최종 변경 시각
     * @since 2026-05-17
     */
    public record Snapshot(
            UUID id,
            UUID userId,
            boolean raidNotificationEnabled,
            boolean pickupNotificationEnabled,
            boolean reportNotificationEnabled,
            boolean systemNotificationEnabled,
            boolean marketingEnabled,
            boolean pushNotificationEnabled,
            OffsetDateTime updatedAt
    ) {
    }
}
