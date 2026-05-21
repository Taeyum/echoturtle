package kr.echoturtle.robotcollection.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.LifecycleStatus;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.RaidType;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

import static lombok.AccessLevel.PRIVATE;
import static lombok.AccessLevel.PROTECTED;

/**
 * engagement-service 의 raid lifecycle 이벤트를 locally 적용한 minimum projection entity.
 *
 * <p>{@code robot_collection.raid_view} 테이블에 매핑되며,
 * {@code cumulative/official-count} 쿼리 시 {@code trash_detection} 과 JOIN 하여
 * {@code raid_type = 'OFFICIAL'} 조건을 충족한다.</p>
 *
 * <p>외래 키 제약은 없다. cross-service eventual consistency 모델에 따라 engagement-service 의
 * raid 와는 loose coupling 을 유지한다.</p>
 *
 * <p>{@code raidType} 은 {@link #applyLifecycleStatus} 로 변경할 수 없다.
 * created 이벤트로만 결정되며 이후 lifecycle 이벤트에서는 status 만 갱신한다.</p>
 *
 * @since 2026-05-16
 */
@Entity
@Table(name = "raid_view", schema = "robot_collection")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class RaidViewEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "raid_type", nullable = false, length = 16, updatable = false)
    private RaidType raidType;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_status", nullable = false, length = 16)
    private LifecycleStatus lifecycleStatus;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Builder(access = PRIVATE)
    private RaidViewEntity(
            final UUID id,
            final RaidType raidType,
            final LifecycleStatus lifecycleStatus,
            final OffsetDateTime updatedAt) {
        this.id = id;
        this.raidType = raidType;
        this.lifecycleStatus = lifecycleStatus;
        this.updatedAt = updatedAt;
    }

    /**
     * 신규 raid_view row 를 생성한다.
     *
     * @param id              레이드 ID
     * @param raidType        레이드 유형
     * @param lifecycleStatus 초기 라이프사이클 상태
     * @param updatedAt       최초 갱신 일시
     * @return 새로운 {@link RaidViewEntity}
     * @since 2026-05-16
     */
    public static RaidViewEntity create(
            final UUID id,
            final RaidType raidType,
            final LifecycleStatus lifecycleStatus,
            final OffsetDateTime updatedAt) {
        return RaidViewEntity.builder()
                .id(id)
                .raidType(raidType)
                .lifecycleStatus(lifecycleStatus)
                .updatedAt(updatedAt)
                .build();
    }

    /**
     * lifecycle_status 와 updated_at 을 갱신한다.
     *
     * <p>{@code raidType} 은 변경하지 않는다. created 이벤트로만 결정되는 불변 속성이다.</p>
     *
     * @param newStatus 새 라이프사이클 상태
     * @param updatedAt 갱신 일시
     * @since 2026-05-16
     */
    public void applyLifecycleStatus(final LifecycleStatus newStatus, final OffsetDateTime updatedAt) {
        this.lifecycleStatus = newStatus;
        this.updatedAt = updatedAt;
    }
}
