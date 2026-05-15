package kr.echoturtle.auth.api.dto;

/**
 * 테스트 픽스처 로그인 응답 DTO.
 *
 * <p>발급된 Access Token 과 요청 파라미터를 그대로 반환하여
 * 호출자가 JWT decode 없이 발급 결과를 즉시 확인할 수 있도록 한다.</p>
 *
 * @param userId      요청에서 전달한 사용자 ID
 * @param role        요청에서 전달한 역할
 * @param accessToken 발급된 Access JWT
 * @since 2026-05-14
 */
public record TestFixtureLoginResponse(
        String userId,
        String role,
        String accessToken
) {}
