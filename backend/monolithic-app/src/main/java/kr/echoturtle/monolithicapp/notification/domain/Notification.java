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

        final Notification notification = new Notification();
        notification.id = id;
        notification.userId = userId;
        notification.type = type;
        notification.title = title;
        notification.body = body;
        notification.linkUrl = linkUrl;
        notification.payload = mutablePayload;
        notification.dedupKey = computeDedupKey(type, mutablePayload);
        notification.readAt = null;
        notification.createdAt = OffsetDateTime.now(clock);
        return notification;
    }

    public void markRead(final OffsetDateTime now) {
        this.readAt = Objects.requireNonNull(now, "now must not be null");
    }

    private static String computeDedupKey(final NotificationType type, final Map<String, Object> payload) {
        final Object raidIdObj = payload.get("raidId");
        final Object participationIdObj = payload.get("participationId");
        final Object reminderHoursObj = payload.get("reminderHours");
        final Object sourceObj = payload.get("source");
        final String raidId = raidIdObj == null ? null : raidIdObj.toString();
        final String participationId = participationIdObj == null ? null : participationIdObj.toString();
        final String reminderHours = reminderHoursObj == null ? null : reminderHoursObj.toString();
        final String source = sourceObj == null ? null : sourceObj.toString();

        return switch (type) {
            case RAID_START_REMINDER -> raidId == null || reminderHours == null
                    ? null
                    : "RAID_START_REMINDER:" + raidId + ":" + reminderHours;
            case RAID_START -> raidId == null ? null : "RAID_START:" + raidId;
            case RAID_END -> raidId == null ? null : "RAID_END:" + raidId;
            case RAID_CANCELLED -> raidId == null ? null : "RAID_CANCELLED:" + raidId;
            case PARTICIPATION_APPROVED -> participationId == null ? null : "PARTICIPATION_APPROVED:" + participationId;
            case POINTS_EARNED -> raidId == null || source == null ? null : "POINTS_EARNED:" + source + ":" + raidId;
        };
    }
}
