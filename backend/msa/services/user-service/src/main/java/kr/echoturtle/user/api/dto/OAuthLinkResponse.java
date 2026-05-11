package kr.echoturtle.user.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.user.domain.UserOAuthLink;

/**
 * OAuth 연결 정보 응답 DTO.
 *
 * @param id        연결 ID
 * @param provider  OAuth 제공자 (GOOGLE | KAKAO | NAVER)
 * @param linkedAt  연결 완료 시각
 * @since 2026-05-10
 */
public record OAuthLinkResponse(
        UUID id,
        String provider,
        OffsetDateTime linkedAt
) {

    /**
     * {@link UserOAuthLink} 엔티티로부터 응답 DTO를 생성한다.
     *
     * @param link UserOAuthLink 엔티티
     * @return 응답 DTO
     */
    public static OAuthLinkResponse from(UserOAuthLink link) {
        return new OAuthLinkResponse(
            link.getId(),
            link.getProvider().name(),
            link.getLinkedAt()
        );
    }
}
