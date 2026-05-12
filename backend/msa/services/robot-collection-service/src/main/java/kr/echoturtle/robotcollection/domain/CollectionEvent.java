package kr.echoturtle.robotcollection.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import kr.echoturtle.common.domain.BaseEntity;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * 수거 이벤트 Aggregate 루트 — 로봇 자동 수거 또는 시민 신고 수거가 발생할 때마다 생성된다.
 *
 * <p>V001 schema {@code robot_collection.collection_events} 테이블에 매핑된다.
 * PK(UUID)는 {@code UuidV7Generator}로 application-side에서 발급 후 빌더에 전달해야 한다.</p>
 *
 * <p>불변식:
 * <ul>
 *   <li>{@code source = ROBOT_AUTO} 이면 {@code robotId} 가 반드시 존재한다.</li>
 *   <li>{@code source = CITIZEN_REPORT} 이면 {@code userId} 가 반드시 존재한다.</li>
 *   <li>{@code count} 는 1 이상이어야 한다.</li>
 * </ul>
 * </p>
 *
 * <p>다른 서비스의 Aggregate({@code raid}, {@code robot_device}, {@code user})는
 * opaque UUID reference({@code raidId}, {@code robotId}, {@code userId})로만 참조한다.
 * cross-domain {@code @ManyToOne}/@OneToMany/cascade 는 금지한다.</p>
 *
 * @since 2026-05-12
 */
@Entity
@Table(
        name = "collection_events",
        schema = "robot_collection",
        indexes = {
                @Index(name = "collection_events_raid_idx", columnList = "raid_id")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CollectionEvent extends BaseEntity {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(columnDefinition = "uuid")
    private UUID id;

    /**
     * 연관 레이드 ID. 레이드 외 수거 시 {@code null}.
     * engagement-service 소유 — opaque UUID reference.
     */
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "raid_id", columnDefinition = "uuid")
    private UUID raidId;

    /**
     * 수거를 수행한 로봇 디바이스 ID. {@code CITIZEN_REPORT} 시 {@code null} 허용.
     * robot-device-service 소유 — opaque UUID reference.
     */
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "robot_id", columnDefinition = "uuid")
    private UUID robotId;

    /**
     * 신고한 시민 사용자 ID. {@code ROBOT_AUTO} 시 {@code null} 허용.
     * user-service 소유 — opaque UUID reference.
     */
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid")
    private UUID userId;

    /**
     * 수거 출처. NOT NULL.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 16)
    private CollectionSource source;

    /**
     * 수거된 쓰레기 유형. NOT NULL.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "trash_type", nullable = false, length = 16)
    private TrashType trashType;

    /**
     * 단일 수거 이벤트에서 수거한 쓰레기 개수. 기본값 1.
     */
    @Column(nullable = false)
    private Integer count;

    /**
     * 수거 무게(그램). 선택적.
     */
    @Column(name = "weight_g")
    private Integer weightG;

    /**
     * 수거 위치. 좌표가 없는 수거 이벤트는 {@code null}.
     */
    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(name = "location", columnDefinition = "geography(Point,4326)")
    private Point location;

    /**
     * 수거 발생 시각 (UTC TIMESTAMPTZ). NOT NULL.
     */
    @Column(name = "collected_at", nullable = false)
    private OffsetDateTime collectedAt;

    /**
     * 수거 이벤트를 생성한다.
     *
     * <p>빌더를 통해 생성 시 불변식 검증 ({@link #validate()})을 수행한다.
     * {@code id}는 호출 전에 {@code UuidV7Generator}로 반드시 발급해야 한다.</p>
     *
     * @param id          이벤트 UUID. null 이면 {@link NullPointerException}
     * @param raidId      레이드 ID. 레이드 외 수거 시 null 허용
     * @param robotId     로봇 디바이스 ID. CITIZEN_REPORT 시 null 허용
     * @param userId      시민 사용자 ID. ROBOT_AUTO 시 null 허용
     * @param source      수거 출처
     * @param trashType   쓰레기 유형
     * @param count       수거 개수. null 이면 1
     * @param weightG     수거 무게(그램). nullable
     * @param location    수거 위치. nullable
     * @param collectedAt 수거 발생 시각 (UTC)
     * @since 2026-05-12
     */
    @Builder
    private CollectionEvent(
            final UUID id,
            final UUID raidId,
            final UUID robotId,
            final UUID userId,
            final CollectionSource source,
            final TrashType trashType,
            final Integer count,
            final Integer weightG,
            final Point location,
            final OffsetDateTime collectedAt) {
        this.id = Objects.requireNonNull(id, "CollectionEvent.id는 UuidV7Generator로 반드시 발급해야 합니다.");
        this.raidId = raidId;
        this.robotId = robotId;
        this.userId = userId;
        this.source = Objects.requireNonNull(source, "source는 null일 수 없습니다.");
        this.trashType = Objects.requireNonNull(trashType, "trashType은 null일 수 없습니다.");
        this.count = count != null ? count : 1;
        this.weightG = weightG;
        this.location = location;
        this.collectedAt = Objects.requireNonNull(collectedAt, "collectedAt은 null일 수 없습니다.");
        this.validate();
    }

    /**
     * 도메인 불변식을 검증한다.
     *
     * @throws IllegalArgumentException source-actor 일관성 위반 시, 또는 count 가 1 미만 시
     * @since 2026-05-12
     */
    private void validate() {
        if (this.source == CollectionSource.ROBOT_AUTO && this.robotId == null) {
            throw new IllegalArgumentException("ROBOT_AUTO 수거는 robotId가 반드시 필요합니다.");
        }
        if (this.source == CollectionSource.CITIZEN_REPORT && this.userId == null) {
            throw new IllegalArgumentException("CITIZEN_REPORT 수거는 userId가 반드시 필요합니다.");
        }
        if (this.count < 1) {
            throw new IllegalArgumentException("count는 1 이상이어야 합니다. 실제값: " + this.count);
        }
    }
}
