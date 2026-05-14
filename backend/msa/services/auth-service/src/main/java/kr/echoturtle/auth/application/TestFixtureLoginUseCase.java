package kr.echoturtle.auth.application;

import java.util.UUID;
import kr.echoturtle.auth.application.dto.TestFixtureLoginResult;
import kr.echoturtle.auth.infrastructure.jwt.JwtTokenIssuer;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * 테스트 픽스처 로그인 유스케이스.
 *
 * <p>OAuth provider 교환 없이 지정된 userId/role 로 Access JWT 를 직접 발급한다.
 * local 프로파일 + {@code auth.test-fixture.enabled=true} 환경에서만 활성화된다.</p>
 *
 * <p>트랜잭션 불필요 — Redis/DB 쓰기 없이 JWT 를 메모리에서만 서명·반환한다.</p>
 *
 * @since 2026-05-14
 */
@Profile("local")
@ConditionalOnProperty(name = "auth.test-fixture.enabled", havingValue = "true")
@Service
@RequiredArgsConstructor
public class TestFixtureLoginUseCase {

    private final JwtTokenIssuer jwtTokenIssuer;

    /**
     * 요청된 userId/role 로 Access JWT 를 발급하고 결과 DTO 를 반환한다.
     *
     * <p>userId 가 UUID 형식이 아닌 경우 무작위 UUID 를 생성하여 JWT sub 클레임에 사용한다.
     * {@code accountState} 는 {@code REGISTERED} 로 고정된다.</p>
     *
     * @param userId 사용자 ID (UUID 문자열, 형식 불일치 시 무작위 UUID 사용)
     * @param role   사용자 역할 (HOST | PARTICIPANT | OUTSIDER)
     * @return 발급된 userId, role, accessToken 을 담은 결과 DTO
     * @since 2026-05-14
     */
    public TestFixtureLoginResult login(final String userId, final String role) {
        final UUID subjectId = parseOrGenerate(userId);
        final String securityRole = toSecurityRole(role);
        final String accessToken = this.jwtTokenIssuer.issueAccess(
                subjectId,
                securityRole,
                "REGISTERED",
                null
        );
        return new TestFixtureLoginResult(subjectId.toString(), role, accessToken);
    }

    /**
     * .http 시나리오 의 참여 시점 역할명을 Spring Security PreAuthorize 가 검증하는 role 명으로 매핑한다.
     *
     * <p>HOST 는 official raid 생성 권한을 가지므로 ADMIN 으로, PARTICIPANT / OUTSIDER 는
     * 일반 사용자 권한이 필요한 endpoint 호출용으로 USER 로 매핑한다. 매핑되지 않는 입력은 그대로 통과한다.</p>
     *
     * @param fixtureRole .http 시나리오 의 raid 참여 역할 (HOST, PARTICIPANT, OUTSIDER)
     * @return Spring Security 가 인식하는 role 명 (ADMIN, USER)
     */
    private static String toSecurityRole(final String fixtureRole) {
        return switch (fixtureRole) {
            case "HOST" -> "ADMIN";
            case "PARTICIPANT", "OUTSIDER" -> "USER";
            default -> fixtureRole;
        };
    }

    /**
     * 문자열을 UUID 로 파싱한다. 파싱 실패 시 무작위 UUID 를 반환한다.
     *
     * @param value 파싱 대상 문자열
     * @return 파싱된 UUID 또는 무작위 UUID
     */
    private static UUID parseOrGenerate(final String value) {
        try {
            return UUID.fromString(value);
        } catch (final IllegalArgumentException ignored) {
            return UUID.randomUUID();
        }
    }
}
