package kr.echoturtle.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.common.domain.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 알림 Aggregate Root.
 *
 * <p>수신자(recipient_id)는 user_core.users의 UUID 참조다.
 * cross-domain JPA 연관을 금지하므로 @ManyToOne 미사용.</p>
 *
 * <p>불변식:
 * <ul>
 *   <li>생성 후 title/body/actionUrl은 변경하지 않는다 (immutable 메시지).</li>
 *   <li>읽음 처리는 {@link #markRead()} 1회만 허용하며 이미 읽은 경우 멱등 동작한다.</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-10
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "notifications", schema = "user_core")
public class Notification extends BaseEntity {

    /** UUIDv7 — 애플리케이션 발급. */
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** 수신자 사용자 ID (user_core.users.id — opaque UUID 참조). */
    @Column(name = "recipient_id", nullable = false, updatable = false)
    private UUID recipientId;

    /** 알림 유형. */
    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 64)
    private NotificationType notificationType;

    /** 알림 제목. */
    @Column(name = "title", nullable = false, length = 256)
    private String title;

    /** 알림 본문. */
    @Column(name = "body", nullable = false, columnDefinition = "TEXT")
    private String body;

    /** 알림 클릭 시 이동할 URL (nullable). */
    @Column(name = "action_url", length = 512)
    private String actionUrl;

    /** 읽음 여부 — 기본값 false. */
    @Column(name = "is_read", nullable = false)
    private boolean read;

    /**
     * 알림을 생성한다.
     *
     * <p>초기 상태는 is_read=false다.</p>
     *
     * @param id               UUIDv7 식별자
     * @param recipientId      수신자 사용자 ID
     * @param notificationType 알림 유형
     * @param title            알림 제목
     * @param body             알림 본문
     * @param actionUrl        클릭 시 이동할 URL (null 허용)
     * @return 새 {@link Notification} 인스턴스
     */
    public static Notification create(
            UUID id,
            UUID recipientId,
            NotificationType notificationType,
            String title,
            String body,
            String actionUrl) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        Objects.requireNonNull(notificationType, "notificationType must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(body, "body must not be null");

        Notification n = new Notification();
        n.id = id;
        n.recipientId = recipientId;
        n.notificationType = notificationType;
        n.title = title;
        n.body = body;
        n.actionUrl = actionUrl;
        n.read = false;
        return n;
    }

    /**
     * 알림을 읽음 처리한다.
     *
     * <p>이미 읽음 상태이면 멱등하게 동작한다.</p>
     */
    public void markRead() {
        this.read = true;
    }

    /**
     * 알림이 읽지 않은 상태인지 확인한다.
     *
     * @return 읽지 않았으면 {@code true}
     */
    public boolean isUnread() {
        return !this.read;
    }
}
