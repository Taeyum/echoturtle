package kr.echoturtle.monolithicapp.engagement.dto;

import kr.echoturtle.monolithicapp.engagement.domain.Turtle;

import java.util.UUID;

/**
 * 내 거북이 프로필 응답 DTO.
 *
 * <p>{@link #from(Turtle)} 정적 팩토리로 엔티티에서 변환한다.</p>
 * <p>{@code expToNextLevel}은 다음 레벨까지 필요한 exp를 계산하여 제공한다.</p>
 *
 * @param userId        사용자 ID (PK)
 * @param level         현재 레벨
 * @param exp           현재 경험치
 * @param expToNextLevel 다음 레벨까지 필요한 경험치
 * @param totalPickups  누적 수거 횟수
 * @param totalPoints   누적 포인트
 * @since 2026-04-23
 */
public record TurtleStatsResponse(
        UUID userId,
        Integer level,
        Integer exp,
        Integer expToNextLevel,
        Integer totalPickups,
        Integer totalPoints
) {

    /**
     * {@link Turtle} 엔티티에서 응답 DTO를 생성한다.
     *
     * @param t 거북이 엔티티
     * @return 거북이 통계 응답 DTO
     * @since 2026-04-23
     */
    public static TurtleStatsResponse from(final Turtle t) {
        final int expToNext = t.getLevel() * 100 - t.getExp();
        return new TurtleStatsResponse(
                t.getUserId(),
                t.getLevel(),
                t.getExp(),
                expToNext,
                t.getTotalPickups(),
                t.getTotalPoints()
        );
    }
}
