package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.application.dto.TestAuthTokenCommand;
import kr.echoturtle.monolithicapp.auth.application.dto.TestAuthTokenResult;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TestJwtIssueUseCase} 정책 테스트.
 *
 * @since 2026-05-04
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("테스트 JWT 발급 유스케이스")
class TestJwtIssueUseCaseTest {

    @Mock
    private JwtTokenIssuer jwtTokenIssuer;

    private final JwtKeyProperties jwtKeyProperties = new JwtKeyProperties(
            "http://localhost:8080/auth",
            "kid-test",
            null,
            null,
            3600,
            1209600
    );

    @Nested
    @DisplayName("토큰 발급")
    class Issue {

        @Test
        @DisplayName("ROLE_ prefix가 붙은 role 요청을 프로젝트 role claim으로 정규화한다")
        void normalizesRolePrefix() {
            final TestAuthProperties properties = new TestAuthProperties(
                    true,
                    "secret",
                    Set.of("USER", "ADMIN", "SUPER_ADMIN")
            );
            final TestJwtIssueUseCase useCase = new TestJwtIssueUseCase(
                    properties,
                    jwtTokenIssuer,
                    jwtKeyProperties
            );
            final UUID userId = UUID.randomUUID();
            when(jwtTokenIssuer.issueAccess(userId, "ADMIN", "REGISTERED", null))
                    .thenReturn("access-token");

            final TestAuthTokenResult response = useCase.issue(
                    "secret",
                    new TestAuthTokenCommand(userId, "ROLE_ADMIN", null, null)
            );

            assertThat(response.accessToken()).isEqualTo("access-token");
            assertThat(response.expiresIn()).isEqualTo(3600);
        }

        @Test
        @DisplayName("role과 accountState가 비어 있으면 USER/REGISTERED로 발급한다")
        void appliesDefaults() {
            final TestAuthProperties properties = new TestAuthProperties(true, "secret", Set.of("USER"));
            final TestJwtIssueUseCase useCase = new TestJwtIssueUseCase(
                    properties,
                    jwtTokenIssuer,
                    jwtKeyProperties
            );
            final UUID userId = UUID.randomUUID();
            when(jwtTokenIssuer.issueAccess(userId, "USER", "REGISTERED", null))
                    .thenReturn("access-token");

            useCase.issue("secret", new TestAuthTokenCommand(userId, null, null, null));

            final ArgumentCaptor<String> roleCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<String> stateCaptor = ArgumentCaptor.forClass(String.class);
            verify(jwtTokenIssuer).issueAccess(
                    org.mockito.Mockito.eq(userId),
                    roleCaptor.capture(),
                    stateCaptor.capture(),
                    org.mockito.Mockito.isNull()
            );
            assertThat(roleCaptor.getValue()).isEqualTo("USER");
            assertThat(stateCaptor.getValue()).isEqualTo("REGISTERED");
        }
    }

    @Nested
    @DisplayName("요청 거부")
    class Reject {

        @Test
        @DisplayName("테스트 키가 다르면 401을 반환한다")
        void rejectsWrongKey() {
            final TestJwtIssueUseCase useCase = new TestJwtIssueUseCase(
                    new TestAuthProperties(true, "secret", Set.of("USER")),
                    jwtTokenIssuer,
                    jwtKeyProperties
            );

            assertThatThrownBy(() -> useCase.issue(
                    "wrong",
                    new TestAuthTokenCommand(UUID.randomUUID(), "USER", null, null)
            ))
                    .isInstanceOf(ResponseStatusException.class)
                    .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        @DisplayName("허용 목록에 없는 role은 400을 반환한다")
        void rejectsRoleOutsideAllowlist() {
            final TestJwtIssueUseCase useCase = new TestJwtIssueUseCase(
                    new TestAuthProperties(true, "secret", Set.of("USER")),
                    jwtTokenIssuer,
                    jwtKeyProperties
            );

            assertThatThrownBy(() -> useCase.issue(
                    "secret",
                    new TestAuthTokenCommand(UUID.randomUUID(), "ADMIN", null, null)
            ))
                    .isInstanceOf(ResponseStatusException.class)
                    .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                    .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        @DisplayName("지원하지 않는 accountState는 400을 반환한다")
        void rejectsUnsupportedAccountState() {
            final TestJwtIssueUseCase useCase = new TestJwtIssueUseCase(
                    new TestAuthProperties(true, "secret", Set.of("USER")),
                    jwtTokenIssuer,
                    jwtKeyProperties
            );

            assertThatThrownBy(() -> useCase.issue(
                    "secret",
                    new TestAuthTokenCommand(UUID.randomUUID(), "USER", "ACTIVE", null)
            ))
                    .isInstanceOf(ResponseStatusException.class)
                    .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                    .isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }
}
