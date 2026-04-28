package kr.echoturtle.monolithicapp.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 알림 Aggregate Root — {@code notifications} 테이블에 매핑되는 JPA 엔티티.
 *
 * <p>PK(id)는 호출자가 UUIDv7로 발급하여 전달한다.
 * payload에는 {@code "v"} 키가 자동으로 삽입된다.
 * 호출자가 {@code "v"} 키를 직접 포함하면 {@link IllegalArgumentException}을 던진다.</p>
 *
 * <p>dedupKey는 type별로 자동 생성된다:
 * <ul>
 *   <li>RAID_START → {@code RAID_START:{raidId}}</li>
 *   <li>RAID_END → {@code RAID_END:{raidId}}</li>
 *   <li>POINTS_EARNED → {@code POINTS_EARNED:RAID_COMPLETED:{raidId}}</li>
 *   <li>payload에 {@code raidId}가 없으면 null</li>
 * </ul>
 * </p>
 *
 * @since 2026-04-28
 */
@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", columnDefinition = "uuid")
    private UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", nullable = false, columnDefinition = "uuid")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 32)
    private NotificationType type;

    @Column(name = "title", nullable = false, columnDefinition = "TEXT")
    private String title;

    @Column(name = "body", nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(name = "link_url", columnDefinition = "TEXT")
    private String linkUrl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> payload;

    @Column(name = "dedup_key", columnDefinition = "TEXT")
    private String dedupKey;

    @Column(name = "read_at")
    private OffsetDateTime readAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    /**
     * 알림 인스턴스를 생성하는 factory 메서드.
     *
     * <p>payload에 {@code "v"} 키가 포함되어 있으면 {@link IllegalArgumentException}을 던진다.
     * 내부에서 {@code payload.put("v", 1)}을 자동으로 수행한다.</p>
     *
     * @param id      UUIDv7로 발급된 알림 ID
     * @param userId  수신자 사용자 ID
     * @param type    알림 유형
     * @param title   알림 제목
     * @param body    알림 본문
     * @param linkUrl 연결 URL (nullable)
     * @param payload 추가 데이터 맵 (nullable — null이면 빈 맵으로 처리)
     * @param clock   현재 시각 계산에 사용할 Clock
     * @return 생성된 Notification 인스턴스
     * @throws IllegalArgumentException payload에 {@code "v"} 키가 포함된 경우
     * @since 2026-04-28
     */
    public static Notification create(
            final UUID id,
            final UUID userId,
            final NotificationType type,
            final String title,
            final String body,
            final String linkUrl,
            final Map<String, Object> payload,
            final Clock clock) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(body, "body must not be null");
        Objects.requireNonNull(clock, "clock must not be null");

        final Map<String, Object> mutablePayload = payload == null ? new HashMap<>() : new HashMap<>(payload);
        if (mutablePayload.containsKey("v")) {
            throw new IllegalArgumentException("payload must not contain reserved key 'v'");
        }
        mutablePayload.put("v", 1);

        final String computedDedupKey = computeDedupKey(type, mutablePayload);

        final Notification notification = new Notification();
        notification.id = id;
        notification.userId = userId;
        notification.type = type;
        notification.title = title;
        notification.body = body;
        notification.linkUrl = linkUrl;
        notification.payload = mutablePayload;
        notification.dedupKey = computedDedupKey;
        notification.readAt = null;
        notification.createdAt = OffsetDateTime.now(clock);
        return notification;
    }

    /**
     * 읽음 처리 시각을 기록한다.
     *
     * @param now 읽음 처리 시각
     */
    public void markRead(final OffsetDateTime now) {
        this.readAt = Objects.requireNonNull(now, "now must not be null");
    }

    private static String computeDedupKey(final NotificationType type, final Map<String, Object> payload) {
        final Object raidIdObj = payload.get("raidId");
        if (raidIdObj == null) {
            return null;
        }
        final String raidId = raidIdObj.toString();
        return switch (type) {
            case RAID_START -> "RAID_START:" + raidId;
            case RAID_END -> "RAID_END:" + raidId;
            case POINTS_EARNED -> "POINTS_EARNED:RAID_COMPLETED:" + raidId;
        };
    }
}
