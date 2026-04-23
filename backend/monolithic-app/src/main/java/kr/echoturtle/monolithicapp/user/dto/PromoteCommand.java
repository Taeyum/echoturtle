package kr.echoturtle.monolithicapp.user.dto;

/**
 * 게스트 사용자를 등록 회원으로 전환하는 커맨드 DTO.
 *
 * @param email       이메일 주소 (nullable — OAuth provider 동의에 따라 없을 수 있음)
 * @param externalId  OAuth provider 측 사용자 ID
 * @param provider    OAuth provider 식별자 (KAKAO/GOOGLE 등)
 * @param displayName 표시 이름 (nullable)
 * @since 2026-04-23
 */
public record PromoteCommand(
        String email,
        String externalId,
        String provider,
        String displayName
) {}
