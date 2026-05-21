package kr.echoturtle.notification.domain;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Access;
import jakarta.persistence.AccessType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

/**
 * 사용자에게 발송된 알림 엔티티.
 *
 * <p>dedup_key UNIQUE 제약으로 중복 발송을 방지한다.
 * payload 는 JSONB 로 저장되며, 스키마 버전 {@code v} 키를 반드시 포함해야 한다.</p>
 *
 * <p>MSA 분리 원칙에 따라 users 테이블에 대한 FK 를 갖지 않는다.
 * 사용자 탈퇴 연동은 user.deleted Kafka 이벤트 consumer / nightly cleanup 으로 처리한다.</p>
 *
 * @since 2026-05-17
 */
@Entity
@Table(name = "notifications", schema = "notification_core")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Access(AccessType.FIELD)
public class Notification {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", columnDefinition = "uuid")
    private UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid", nullable = false)
    private UUID userId;

    @Column(name = "type", nullable = false)
    private String type;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "body", nullable = false, length = 1000)
    private String body;

    @Column(name = "link_url", length = 2048)
    private String linkUrl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", columnDefinition = "jsonb", nullable = false)
    private JsonNode payload;

    @Column(name = "dedup_key", nullable = false)
    private String dedupKey;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "read_at")
    private OffsetDateTime readAt;

    @Version
    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 신규 알림 엔티티를 생성한다.
     *
     * @param id       알림 ID (UUIDv7)
     * @param userId   수신 사용자 ID
     * @param type     알림 유형 코드
     * @param title    알림 제목 (최대 200자)
     * @param body     알림 본문 (최대 1000자)
     * @param linkUrl  클릭 시 이동 URL; 없으면 null
     * @param payload  확장 데이터 JSONB (v 키 포함)
     * @param dedupKey 중복 발송 방지 키
     * @param now      생성 기준 시각
     * @return 초기화된 Notification 엔티티
     * @since 2026-05-17
     */
    public static Notification create(
            final UUID id,
            final UUID userId,
            final String type,
            final String title,
            final String body,
            final String linkUrl,
            final JsonNode payload,
            final String dedupKey,
            final OffsetDateTime now) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(body, "body must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
        Objects.requireNonNull(dedupKey, "dedupKey must not be null");
        Objects.requireNonNull(now, "now must not be null");

        final Notification entity = new Notification();
        entity.id = id;
        entity.userId = userId;
        entity.type = type;
        entity.title = title;
        entity.body = body;
        entity.linkUrl = linkUrl;
        entity.payload = payload;
        entity.dedupKey = dedupKey;
        entity.read = false;
        entity.readAt = null;
        entity.version = 0;
        entity.createdAt = now;
        entity.updatedAt = now;
        return entity;
    }

    /**
     * 알림을 읽음 상태로 전환한다.
     *
     * <p>이미 읽음 처리된 알림에 대한 재호출은 멱등하게 무시한다.</p>
     *
     * @param clock 읽음 기준 시각 제공 Clock
     * @since 2026-05-17
     */
    public void markRead(final Clock clock) {
        Objects.requireNonNull(clock, "clock must not be null");
        if (this.read) {
            return;
        }
        final OffsetDateTime now = OffsetDateTime.now(clock.withZone(ZoneOffset.UTC));
        this.read = true;
        this.readAt = now;
        this.updatedAt = now;
    }
}
