package kr.echoturtle.auth.application.dto;

/**
 * 테스트 픽스처 로그인 유스케이스 처리 결과.
 *
 * <p>발급된 Access Token 과 요청 파라미터를 반환하여
 * Controller 가 쿠키 부착과 응답 조립에 사용한다.</p>
 *
 * @param userId      발급에 사용된 사용자 ID (UUID 문자열)
 * @param role        요청에서 전달한 역할
 * @param accessToken 발급된 Access JWT
 * @since 2026-05-14
 */
public record TestFixtureLoginResult(
        String userId,
        String role,
        String accessToken
) {}
