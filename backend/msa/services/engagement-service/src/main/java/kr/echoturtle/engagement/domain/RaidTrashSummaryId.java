package kr.echoturtle.engagement.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * {@link RaidTrashSummary} 복합 PK 클래스.
 *
 * <p>{@code (raid_id, trash_type)} 을 복합 키로 사용하며, JPA {@code @IdClass} 계약을 만족한다.
 * Record 는 JPA IdClass 로 사용할 수 없으므로 일반 클래스로 정의한다.</p>
 *
 * @since 2026-05-13
 */
public class RaidTrashSummaryId implements Serializable {

    private UUID raidId;
    private TrashType trashType;

    /**
     * JPA 기본 생성자.
     *
     * @since 2026-05-13
     */
    public RaidTrashSummaryId() {
    }

    /**
     * 복합 PK 를 구성하는 생성자.
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류
     * @since 2026-05-13
     */
    public RaidTrashSummaryId(final UUID raidId, final TrashType trashType) {
        this.raidId = raidId;
        this.trashType = trashType;
    }

    /**
     * 레이드 ID 를 반환한다.
     *
     * @return 레이드 ID
     * @since 2026-05-13
     */
    public UUID getRaidId() {
        return this.raidId;
    }

    /**
     * 쓰레기 종류를 반환한다.
     *
     * @return 쓰레기 종류
     * @since 2026-05-13
     */
    public TrashType getTrashType() {
        return this.trashType;
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RaidTrashSummaryId other)) {
            return false;
        }
        return Objects.equals(this.raidId, other.raidId)
                && Objects.equals(this.trashType, other.trashType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.raidId, this.trashType);
    }
}
