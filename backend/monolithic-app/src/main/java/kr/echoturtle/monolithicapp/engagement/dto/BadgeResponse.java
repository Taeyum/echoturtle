package kr.echoturtle.monolithicapp.engagement.dto;

import kr.echoturtle.monolithicapp.engagement.domain.Badge;
import kr.echoturtle.monolithicapp.engagement.domain.UserBadge;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 뱃지 마스터 응답 DTO.
 *
 * <p>{@link #of(Badge, UserBadge)} 정적 팩토리로 {@link Badge}와 {@link UserBadge}를 조합한다.
 * {@code userBadge}가 null이면 미보유 뱃지로 처리한다.</p>
 *
 * @param id             뱃지 ID
 * @param code           뱃지 코드
 * @param title          뱃지 이름
 * @param description    뱃지 설명
 * @param iconUrl        아이콘 URL
 * @param pointThreshold 획득 기준 포인트
 * @param owned          보유 여부
 * @param awardedAt      수여 일시 (미보유 시 null)
 * @since 2026-04-23
 */
public record BadgeResponse(
        UUID id,
        String code,
        String title,
        String description,
        String iconUrl,
        Integer pointThreshold,
        Boolean owned,
        OffsetDateTime awardedAt
) {

    /**
     * {@link Badge}와 {@link UserBadge}로 응답 DTO를 생성한다.
     *
     * @param b  뱃지 마스터 엔티티
     * @param ub 사용자 뱃지 (미보유 시 null)
     * @return 뱃지 응답 DTO
     * @since 2026-04-23
     */
    public static BadgeResponse of(final Badge b, final UserBadge ub) {
        return new BadgeResponse(
                b.getId(),
                b.getCode(),
                b.getTitle(),
                b.getDescription(),
                b.getIconUrl(),
                b.getPointThreshold(),
                ub != null,
                ub != null ? ub.getAwardedAt() : null
        );
    }
}
