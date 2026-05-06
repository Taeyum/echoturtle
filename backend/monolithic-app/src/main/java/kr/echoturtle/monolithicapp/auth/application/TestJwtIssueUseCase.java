package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.application.dto.TestAuthTokenCommand;
import kr.echoturtle.monolithicapp.auth.application.dto.TestAuthTokenResult;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Set;

/**
 * 개발 환경에서 보호 API 검증용 Access JWT를 발급하는 유스케이스.
 *
 * @since 2026-05-04
 */
@Profile("dev & test-auth")
@ConditionalOnProperty(prefix = "app.test.auth", name = "enabled", havingValue = "true")
@Service
public class TestJwtIssueUseCase {

    private static final String DEFAULT_ROLE = "USER";
    private static final String DEFAULT_ACCOUNT_STATE = "REGISTERED";
    private static final Set<String> SUPPORTED_ROLES = Set.of("USER", "ADMIN", "SUPER_ADMIN");
    private static final Set<String> SUPPORTED_ACCOUNT_STATES = Set.of("GUEST", "REGISTERED");

    private final TestAuthProperties properties;
    private final JwtTokenIssuer jwtTokenIssuer;
    private final JwtKeyProperties jwtKeyProperties;

    public TestJwtIssueUseCase(
            final TestAuthProperties properties,
            final JwtTokenIssuer jwtTokenIssuer,
            final JwtKeyProperties jwtKeyProperties) {
        this.properties = properties;
        this.jwtTokenIssuer = jwtTokenIssuer;
        this.jwtKeyProperties = jwtKeyProperties;
    }

    /**
     * 테스트용 Access JWT를 발급한다.
     *
     * @param requestKey 테스트 토큰 발급 키
     * @param command    토큰 subject 명령
     * @return Access token 발급 결과
     */
    public TestAuthTokenResult issue(final String requestKey, final TestAuthTokenCommand command) {
        validateKey(requestKey);
        final String role = resolveRole(command.role());
        final String accountState = resolveAccountState(command.accountState());
        final String accessToken = this.jwtTokenIssuer.issueAccess(
                command.userId(),
                role,
                accountState,
                command.guestId());
        return new TestAuthTokenResult(accessToken, this.jwtKeyProperties.accessTtlSeconds());
    }

    private void validateKey(final String requestKey) {
        if (!StringUtils.hasText(requestKey)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing test auth key");
        }
        if (!MessageDigest.isEqual(
                this.properties.key().getBytes(StandardCharsets.UTF_8),
                requestKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid test auth key");
        }
    }

    private String resolveRole(final String requestedRole) {
        final String role = StringUtils.hasText(requestedRole)
                ? TestAuthProperties.normalizeRole(requestedRole)
                : DEFAULT_ROLE;
        if (!SUPPORTED_ROLES.contains(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported role");
        }
        if (!this.properties.allowedRoles().contains(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported role");
        }
        return role;
    }

    private String resolveAccountState(final String requestedAccountState) {
        final String accountState = StringUtils.hasText(requestedAccountState)
                ? requestedAccountState.trim().toUpperCase(Locale.ROOT)
                : DEFAULT_ACCOUNT_STATE;
        if (!SUPPORTED_ACCOUNT_STATES.contains(accountState)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported accountState");
        }
        return accountState;
    }
}
