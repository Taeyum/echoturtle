package kr.echoturtle.monolithicapp.engagement.domain;

import kr.echoturtle.monolithicapp.robotcollection.domain.TrashType;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * {@link RaidTrashSummary}의 복합 PK 클래스.
 *
 * <p>JPA {@code @IdClass} 요구사항: {@code Serializable} 구현, {@code equals/hashCode} 재정의, 기본 생성자 필수.</p>
 *
 * @since 2026-05-13
 */
@NoArgsConstructor
public class RaidTrashSummaryId implements Serializable {

    private UUID raidId;
    private TrashType trashType;

    /**
     * 복합 PK 생성자.
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 유형
     * @since 2026-05-13
     */
    public RaidTrashSummaryId(final UUID raidId, final TrashType trashType) {
        this.raidId = raidId;
        this.trashType = trashType;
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
