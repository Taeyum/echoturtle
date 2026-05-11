package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.UserBadge;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 뱃지 응답 DTO 컨테이너.
 *
 * @since 2026-05-11
 */
public final class BadgeResponse {

    private BadgeResponse() {}

    /**
     * 뱃지 단건 응답 DTO — 사용자 보유 여부를 포함할 수 있다.
     *
     * @param badgeId        뱃지 ID
     * @param code           뱃지 코드
     * @param name           뱃지 이름
     * @param description    뱃지 설명
     * @param iconUrl        아이콘 URL
     * @param pointThreshold 획득 기준 포인트
     * @param owned          보유 여부 (비인증 사용자는 null)
     * @param awardedAt      획득 일시 (미보유 또는 비인증 사용자는 null)
     * @since 2026-05-11
     */
    public record Item(
            UUID badgeId,
            String code,
            String name,
            String description,
            String iconUrl,
            Integer pointThreshold,
            Boolean owned,
            OffsetDateTime awardedAt
    ) {
        /**
         * 뱃지 엔티티와 보유 여부를 조합하여 응답 DTO 를 생성한다.
         *
         * @param badge     뱃지 엔티티
         * @param userBadge 보유 뱃지 엔티티 — 미보유 또는 비인증이면 null 전달 가능
         * @param showOwned 소유 여부를 노출할지 여부 (인증된 사용자 요청일 때 true)
         * @return Item DTO
         * @since 2026-05-11
         */
        public static Item of(final Badge badge, /* @Nullable */ final UserBadge userBadge, final boolean showOwned) {
            if (!showOwned) {
                return new Item(
                        badge.getId(),
                        badge.getCode(),
                        badge.getTitle(),
                        badge.getDescription(),
                        badge.getIconUrl(),
                        badge.getPointThreshold(),
                        null,
                        null
                );
            }
            final boolean isOwned = userBadge != null;
            return new Item(
                    badge.getId(),
                    badge.getCode(),
                    badge.getTitle(),
                    badge.getDescription(),
                    badge.getIconUrl(),
                    badge.getPointThreshold(),
                    isOwned,
                    isOwned ? userBadge.getAwardedAt() : null
            );
        }
    }
}
