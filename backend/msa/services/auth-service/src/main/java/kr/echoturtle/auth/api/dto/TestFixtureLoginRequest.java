package kr.echoturtle.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 테스트 픽스처 로그인 요청 DTO.
 *
 * <p>OAuth provider 를 우회하여 지정한 userId/role 로 즉시 JWT 를 발급받는다.
 * local 프로파일 + {@code auth.test-fixture.enabled=true} 환경에서만 허용된다.</p>
 *
 * @param userId 인증할 사용자 ID (임의 식별자, JWT sub 클레임에 사용)
 * @param role   사용자 역할 — HOST | PARTICIPANT | OUTSIDER
 * @since 2026-05-14
 */
public record TestFixtureLoginRequest(
        @NotBlank String userId,
        @NotBlank @Pattern(regexp = "HOST|PARTICIPANT|OUTSIDER") String role
) {}
