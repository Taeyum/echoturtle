package kr.echoturtle.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.common.domain.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 사용자별 알림 수신 설정 Entity.
 *
 * <p>user_id가 PK이며 사용자 1명당 설정 1건을 보장한다.
 * 첫 알림 수신 시 기본값(모두 활성)으로 자동 생성한다.</p>
 *
 * @since 2026-05-10
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "notification_preferences", schema = "user_core")
public class NotificationPreference extends BaseEntity {

    /** 사용자 ID — PK이자 users.id 참조 (opaque UUID). */
    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** 레이드 이벤트 알림 활성화 여부. */
    @Column(name = "raid_events_enabled", nullable = false)
    private boolean raidEventsEnabled;

    /** 채팅/사진 이벤트 알림 활성화 여부. */
    @Column(name = "chat_events_enabled", nullable = false)
    private boolean chatEventsEnabled;

    /** 시스템 알림 활성화 여부. */
    @Column(name = "system_enabled", nullable = false)
    private boolean systemEnabled;

    /**
     * Web Push 알림 수신 활성화 여부.
     *
     * <p>notification-service 가 fanout 직전 projection 으로 조회하여
     * {@code false} 인 사용자에게는 Web Push 를 발송하지 않는다.</p>
     */
    @Column(name = "web_push_enabled", nullable = false)
    private boolean webPushEnabled;

    /**
     * 기본 설정(모든 알림 활성)으로 알림 수신 설정을 생성한다.
     *
     * @param userId 사용자 ID
     * @return 새 {@link NotificationPreference} 인스턴스
     */
    public static NotificationPreference createDefault(UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        NotificationPreference pref = new NotificationPreference();
        pref.userId = userId;
        pref.raidEventsEnabled = true;
        pref.chatEventsEnabled = true;
        pref.systemEnabled = true;
        pref.webPushEnabled = true;
        return pref;
    }

    /**
     * 레이드 이벤트 알림 수신 여부를 변경한다.
     *
     * @param enabled 활성화 여부
     */
    public void updateRaidEvents(boolean enabled) {
        this.raidEventsEnabled = enabled;
    }

    /**
     * 채팅 이벤트 알림 수신 여부를 변경한다.
     *
     * @param enabled 활성화 여부
     */
    public void updateChatEvents(boolean enabled) {
        this.chatEventsEnabled = enabled;
    }

    /**
     * 시스템 알림 수신 여부를 변경한다.
     *
     * @param enabled 활성화 여부
     */
    public void updateSystem(boolean enabled) {
        this.systemEnabled = enabled;
    }

    /**
     * Web Push 알림 수신 여부를 변경한다.
     *
     * @param enabled 활성화 여부
     */
    public void updateWebPush(boolean enabled) {
        this.webPushEnabled = enabled;
    }

    /**
     * 주어진 알림 유형에 대해 수신 설정이 활성화되어 있는지 확인한다.
     *
     * @param type 알림 유형
     * @return 활성화 상태이면 {@code true}
     */
    public boolean isEnabledFor(NotificationType type) {
        return switch (type) {
            case RAID_COMPLETED, RAID_CANCELLED -> this.raidEventsEnabled;
            case PHOTO_CONFIRMED -> this.chatEventsEnabled;
            case SYSTEM -> this.systemEnabled;
        };
    }
}
