package kr.echoturtle.engagement.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 사용자 활동 로그 엔티티.
 *
 * <p>{@code engagement.activity_log} 테이블에 매핑된다.
 * PK 는 UUIDv7 — 시간순 정렬이 내재하여 cursor pagination 에 활용한다.</p>
 *
 * <p>payload 는 {@link ActivityLogType} 에 따라 다른 JSON 구조를 가진다.
 * JSONB 타입이므로 {@code @JdbcTypeCode(SqlTypes.JSON)} 으로 매핑한다.</p>
 *
 * <p>쓰기는 {@link #ofRaidJoined}, {@link #ofRaidVerified}, {@link #ofRaidCompleted},
 * {@link #ofBadgeEarned} 팩토리 메서드를 통해서만 수행한다.
 * 도메인 규칙을 팩토리 메서드 내부에 캡슐화하여 잘못된 상태 생성을 방지한다.</p>
 *
 * @since 2026-05-17
 */
@Entity
@Table(name = "activity_log", schema = "engagement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ActivityLog {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", columnDefinition = "uuid", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 32, updatable = false)
    private ActivityLogType type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb", updatable = false)
    private JsonNode payload;

    @Column(name = "created_at", nullable = false, updatable = false,
            columnDefinition = "TIMESTAMPTZ DEFAULT now()")
    private Instant createdAt;

    /**
     * 내부 빌더 생성자 — 팩토리 메서드에서만 호출한다.
     *
     * @param id        활동 로그 ID (UUIDv7)
     * @param userId    사용자 ID
     * @param type      활동 유형
     * @param payload   활동 세부 데이터 (JSONB)
     * @param createdAt 활동 발생 시각
     * @since 2026-05-17
     */
    @Builder
    private ActivityLog(
            final UUID id,
            final UUID userId,
            final ActivityLogType type,
            final JsonNode payload,
            final Instant createdAt) {
        this.id = id;
        this.userId = userId;
        this.type = type;
        this.payload = payload != null ? payload : JsonNodeFactory.instance.objectNode();
        this.createdAt = createdAt != null ? createdAt : Instant.now();
    }

    /**
     * 레이드 참여 신청 완료 활동 로그를 생성한다.
     *
     * @param id     활동 로그 ID (UUIDv7)
     * @param userId 사용자 ID
     * @param raidId 참여한 레이드 ID
     * @return RAID_JOINED 유형의 활동 로그
     * @since 2026-05-17
     */
    public static ActivityLog ofRaidJoined(
            final UUID id, final UUID userId, final UUID raidId) {
        final ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("raidId", raidId.toString());
        return ActivityLog.builder()
                .id(id)
                .userId(userId)
                .type(ActivityLogType.RAID_JOINED)
                .payload(payload)
                .createdAt(Instant.now())
                .build();
    }

    /**
     * 레이드 참여 인증 완료 활동 로그를 생성한다.
     *
     * @param id     활동 로그 ID (UUIDv7)
     * @param userId 사용자 ID
     * @param raidId 인증한 레이드 ID
     * @return RAID_VERIFIED 유형의 활동 로그
     * @since 2026-05-17
     */
    public static ActivityLog ofRaidVerified(
            final UUID id, final UUID userId, final UUID raidId) {
        final ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("raidId", raidId.toString());
        return ActivityLog.builder()
                .id(id)
                .userId(userId)
                .type(ActivityLogType.RAID_VERIFIED)
                .payload(payload)
                .createdAt(Instant.now())
                .build();
    }

    /**
     * 레이드 참여 완료(보상 수령) 활동 로그를 생성한다.
     *
     * @param id          활동 로그 ID (UUIDv7)
     * @param userId      사용자 ID
     * @param raidId      완료한 레이드 ID
     * @param pointsEarned 획득한 포인트
     * @return RAID_COMPLETED 유형의 활동 로그
     * @since 2026-05-17
     */
    public static ActivityLog ofRaidCompleted(
            final UUID id, final UUID userId, final UUID raidId, final int pointsEarned) {
        final ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("raidId", raidId.toString());
        payload.put("pointsEarned", pointsEarned);
        return ActivityLog.builder()
                .id(id)
                .userId(userId)
                .type(ActivityLogType.RAID_COMPLETED)
                .payload(payload)
                .createdAt(Instant.now())
                .build();
    }

    /**
     * 뱃지 획득 활동 로그를 생성한다.
     *
     * @param id        활동 로그 ID (UUIDv7)
     * @param userId    사용자 ID
     * @param badgeId   획득한 뱃지 ID
     * @param badgeCode 획득한 뱃지 코드
     * @return BADGE_EARNED 유형의 활동 로그
     * @since 2026-05-17
     */
    public static ActivityLog ofBadgeEarned(
            final UUID id, final UUID userId, final UUID badgeId, final String badgeCode) {
        final ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("badgeId", badgeId.toString());
        payload.put("badgeCode", badgeCode);
        return ActivityLog.builder()
                .id(id)
                .userId(userId)
                .type(ActivityLogType.BADGE_EARNED)
                .payload(payload)
                .createdAt(Instant.now())
                .build();
    }
}
