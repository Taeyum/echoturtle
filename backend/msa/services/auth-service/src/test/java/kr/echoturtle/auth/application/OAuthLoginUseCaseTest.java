package kr.echoturtle.auth.application;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.auth.application.dto.OAuthLoginResult;
import kr.echoturtle.auth.domain.AuthErrorCode;
import kr.echoturtle.auth.domain.OAuthClient;
import kr.echoturtle.auth.domain.OAuthClientRegistry;
import kr.echoturtle.auth.domain.OAuthUserInfo;
import kr.echoturtle.auth.infrastructure.jwt.IssuedRefresh;
import kr.echoturtle.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.auth.infrastructure.kafka.AuthEventPublisher;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.auth.infrastructure.user.UserContext;
import kr.echoturtle.auth.infrastructure.user.UserServiceClient;
import kr.echoturtle.auth.application.UserServiceUnavailableException;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * OAuthLoginUseCase 단위 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 비율. C-6 guest promotion 시나리오 포함.</p>
 */
@ExtendWith(MockitoExtension.class)
class OAuthLoginUseCaseTest {

    @Mock
    private OAuthClientRegistry registry;
    @Mock
    private JwtTokenIssuer issuer;
    @Mock
    private RefreshTokenStore rtStore;
    @Mock
    private AuthEventPublisher eventPublisher;
    @Mock
    private JwtKeyProperties jwtKeyProperties;
    @Mock
    private UserServiceClient userServiceClient;
    @Mock
    private OAuthClient oauthClient;

    @InjectMocks
    private OAuthLoginUseCase useCase;

    private static final OAuthUserInfo GOOGLE_USER_INFO =
            new OAuthUserInfo("google", "external-123", "test@example.com", "테스트유저", null);
    private static final UserContext REGISTERED_USER = registeredContext(UUID.randomUUID(), false);

    /**
     * REGISTERED 사용자 컨텍스트 fixture — monolithic parity user 필드 포함.
     */
    private static UserContext registeredContext(final UUID userId, final boolean newlyCreated) {
        return new UserContext(
                userId,
                "USER",
                "REGISTERED",
                "test@example.com",
                "테스트유저",
                null,
                null,
                Instant.parse("2026-05-20T00:00:00Z"),
                null,
                Instant.parse("2026-05-20T01:00:00Z"),
                OffsetDateTime.parse("2026-05-20T00:00:00Z"),
                newlyCreated
        );
    }

    /**
     * GUEST 사용자 컨텍스트 fixture — monolithic parity 필드는 null/guestId 만 설정.
     */
    private static UserContext guestContext(final UUID userId, final boolean newlyCreated) {
        return new UserContext(
                userId,
                "USER",
                "GUEST",
                null,
                null,
                null,
                UUID.randomUUID(),
                null,
                null,
                Instant.parse("2026-05-20T01:00:00Z"),
                OffsetDateTime.parse("2026-05-20T00:00:00Z"),
                newlyCreated
        );
    }
    private static final IssuedRefresh ISSUED_REFRESH = new IssuedRefresh(
            "refresh-jwt", UUID.randomUUID(), UUID.randomUUID(), Instant.now().plusSeconds(1209600)
    );

    // ── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: 정상 로그인")
    class HappyPath {

        @Test
        @DisplayName("게스트 없이 OAuth 로그인 성공 — invalidateGuestSession=false")
        void login_noGuest_returnsActiveSession() {
            // Given
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(REGISTERED_USER);
            givenJwtIssuerReturns();

            // When
            final OAuthLoginResult result = useCase.login("google", "auth-code", "https://redirect", null);

            // Then
            assertThat(result.invalidateGuestSession()).isFalse();
            assertThat(result.response().invalidateGuestSession()).isFalse();
            assertThat(result.response().accessToken()).isEqualTo("access-jwt");
            assertThat(result.newRefreshToken()).isEqualTo("refresh-jwt");
        }

        @Test
        @DisplayName("응답 user 필드가 user-service nickname/email 로 채워진다 (monolithic parity)")
        void login_responseUserMirrorsUserContext() {
            // Given
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(REGISTERED_USER);
            givenJwtIssuerReturns();

            // When
            final OAuthLoginResult result = useCase.login("google", "auth-code", "https://redirect", null);

            // Then — user 필드가 응답에 포함되고 nickname / email 이 user-service 값으로 채워짐
            assertThat(result.response().user()).isNotNull();
            assertThat(result.response().user().id()).isEqualTo(REGISTERED_USER.userId());
            assertThat(result.response().user().nickname()).isEqualTo("테스트유저");
            assertThat(result.response().user().email()).isEqualTo("test@example.com");
            assertThat(result.response().user().role()).isEqualTo("USER");
            assertThat(result.response().user().accountState()).isEqualTo("REGISTERED");
            assertThat(result.response().user().promotedAt()).isNotNull();
            assertThat(result.response().user().lastActiveAt()).isNotNull();
            assertThat(result.response().user().createdAt()).isNotNull();
        }

        @Test
        @DisplayName("게스트 있을 때 OAuth 로그인 성공 — invalidateGuestSession=true")
        void login_withGuest_invalidatesGuestSession() {
            // Given
            final UUID guestId = UUID.randomUUID();
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(REGISTERED_USER);
            givenJwtIssuerReturns();

            // When
            final OAuthLoginResult result = useCase.login("google", "auth-code", "https://redirect", guestId);

            // Then
            assertThat(result.invalidateGuestSession()).isTrue();
            assertThat(result.response().invalidateGuestSession()).isTrue();
        }

        @Test
        @DisplayName("user-service 가 반환한 userId 로 JWT sub 클레임이 발급된다")
        void login_jwtSubjectEqualsUserServiceUserId() {
            // Given
            final UUID expectedUserId = UUID.randomUUID();
            final UserContext userCtx = registeredContext(expectedUserId, false);
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(userCtx);
            when(jwtKeyProperties.accessTtlSeconds()).thenReturn(3600L);
            when(issuer.issueAccess(eq(expectedUserId), any(), any(), any())).thenReturn("access-jwt");
            when(issuer.issueRefresh(eq(expectedUserId), any())).thenReturn(ISSUED_REFRESH);

            // When
            final OAuthLoginResult result = useCase.login("google", "auth-code", "https://redirect", null);

            // Then
            assertThat(result.response().userId()).isEqualTo(expectedUserId);
            verify(issuer).issueAccess(eq(expectedUserId), any(), any(), isNull());
        }

        @Test
        @DisplayName("user-service promoteOrCreate 가 guestId=null 로 호출된다 (게스트 없는 경우)")
        void login_noGuest_callsUserServiceWithNullGuestId() {
            // Given
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(REGISTERED_USER);
            givenJwtIssuerReturns();

            // When
            useCase.login("google", "auth-code", "https://redirect", null);

            // Then
            verify(userServiceClient).promoteOrCreate(isNull(), eq("google"), eq("external-123"), eq("test@example.com"), eq("테스트유저"));
        }

        @Test
        @DisplayName("user-service 가 wasNewlyCreated=true 를 반환하면 응답 isNewUser=true 로 전달된다")
        void login_newlyCreatedUser_isNewUserTrue() {
            // Given
            final UserContext newlyCreated = registeredContext(UUID.randomUUID(), true);
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(newlyCreated);
            givenJwtIssuerReturns();

            // When
            final OAuthLoginResult result = useCase.login("google", "auth-code", "https://redirect", null);

            // Then
            assertThat(result.response().isNewUser()).isTrue();
        }

        @Test
        @DisplayName("user-service 가 wasNewlyCreated=false 를 반환하면 응답 isNewUser=false 로 전달된다")
        void login_existingUser_isNewUserFalse() {
            // Given
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(REGISTERED_USER);
            givenJwtIssuerReturns();

            // When
            final OAuthLoginResult result = useCase.login("google", "auth-code", "https://redirect", null);

            // Then
            assertThat(result.response().isNewUser()).isFalse();
        }
    }

    // ── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("DB nickname null (GUEST 컨텍스트) → signupStatus=PROFILE_SETUP_REQUIRED")
        void login_nullDbNickname_profileSetupRequired() {
            // Given — guest fixture 의 nickname=null
            final UserContext guestCtx = guestContext(UUID.randomUUID(), false);
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(guestCtx);
            givenJwtIssuerReturns();

            // When
            final OAuthLoginResult result = useCase.login("google", "auth-code", "https://redirect", null);

            // Then — DB nickname 이 null 이므로 PROFILE_SETUP_REQUIRED
            assertThat(result.response().signupStatus()).isEqualTo("PROFILE_SETUP_REQUIRED");
            assertThat(result.response().requiredActions()).contains("SET_NICKNAME");
        }

        @Test
        @DisplayName("DB nickname blank → signupStatus=PROFILE_SETUP_REQUIRED")
        void login_blankDbNickname_profileSetupRequired() {
            // Given — REGISTERED 이지만 DB nickname 이 비어 있는 신규 promote 직후 fixture
            final UserContext noDbNicknameCtx = new UserContext(
                    UUID.randomUUID(),
                    "USER",
                    "REGISTERED",
                    "test@example.com",
                    "",
                    null,
                    null,
                    Instant.parse("2026-05-20T00:00:00Z"),
                    null,
                    Instant.parse("2026-05-20T01:00:00Z"),
                    OffsetDateTime.parse("2026-05-20T00:00:00Z"),
                    true
            );
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(noDbNicknameCtx);
            givenJwtIssuerReturns();

            // When
            final OAuthLoginResult result = useCase.login("google", "auth-code", "https://redirect", null);

            // Then
            assertThat(result.response().signupStatus()).isEqualTo("PROFILE_SETUP_REQUIRED");
            assertThat(result.response().requiredActions()).contains("SET_NICKNAME");
        }

        @Test
        @DisplayName("기존 user 재로그인 — DB nickname 존재 + OAuth provider nickname blank → signupStatus=ACTIVE (monolithic parity 회귀방지)")
        void login_existingUserDbNicknameSet_oauthBlank_active() {
            // Given — 카카오 profile_nickname scope 미동의 시 OAuth response nickname 이 blank.
            //         DB nickname 은 이미 설정된 기존 user 재로그인 시나리오.
            final OAuthUserInfo kakaoNoNicknameInfo =
                    new OAuthUserInfo("kakao", "kakao-789", "user@kakao.com", "", null);
            when(registry.resolve("kakao")).thenReturn(oauthClient);
            when(oauthClient.exchange(any(), any())).thenReturn(kakaoNoNicknameInfo);
            givenUserServiceReturns(REGISTERED_USER);
            givenJwtIssuerReturns();

            // When
            final OAuthLoginResult result = useCase.login("kakao", "auth-code", "https://redirect", null);

            // Then — OAuth response 의 빈 nickname 은 무시되고 DB nickname(REGISTERED_USER) 으로 판단
            assertThat(result.response().signupStatus()).isEqualTo("ACTIVE");
            assertThat(result.response().requiredActions()).isEmpty();
        }

        @Test
        @DisplayName("게스트 있을 때 promoteOrCreate 가 guestId 와 함께 호출된다")
        void login_withGuest_callsUserServiceWithGuestId() {
            // Given
            final UUID guestId = UUID.randomUUID();
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(REGISTERED_USER);
            givenJwtIssuerReturns();

            // When
            useCase.login("google", "auth-code", "https://redirect", guestId);

            // Then
            verify(userServiceClient).promoteOrCreate(eq(guestId), any(), any(), any(), any());
        }
    }

    // ── Negative Test (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Test: 실패 시나리오")
    class NegativeTest {

        @Test
        @DisplayName("지원하지 않는 provider 로 로그인 시 BusinessException 발생")
        void login_unsupportedProvider_throwsException() {
            // Given
            when(registry.resolve("unsupported"))
                    .thenThrow(new BusinessException(AuthErrorCode.UNSUPPORTED_PROVIDER));

            // When / Then
            assertThatThrownBy(() -> useCase.login("unsupported", "code", "uri", null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AuthErrorCode.UNSUPPORTED_PROVIDER));
            verify(userServiceClient, never()).promoteOrCreate(any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("user-service 503 응답 시 UserServiceUnavailableException 발생")
        void login_userService503_throwsUnavailableException() {
            // Given
            givenOAuthExchangeSuccess();
            when(userServiceClient.promoteOrCreate(any(), any(), any(), any(), any()))
                    .thenThrow(new UserServiceUnavailableException("503 Service Unavailable"));

            // When / Then
            assertThatThrownBy(() -> useCase.login("google", "code", "uri", null))
                    .isInstanceOf(UserServiceUnavailableException.class);
        }

        @Test
        @DisplayName("user-service 503 시 JWT 발급이 시도되지 않는다")
        void login_userServiceFails_noJwtIssued() {
            // Given
            givenOAuthExchangeSuccess();
            when(userServiceClient.promoteOrCreate(any(), any(), any(), any(), any()))
                    .thenThrow(new UserServiceUnavailableException("503"));

            // When / Then
            assertThatThrownBy(() -> useCase.login("google", "code", "uri", null))
                    .isInstanceOf(UserServiceUnavailableException.class);
            verify(issuer, never()).issueAccess(any(), any(), any(), any());
        }

        @Test
        @DisplayName("동시 promote 요청 — user-service 멱등 처리로 동일 userId 반환 시 정상 완료")
        void login_concurrentPromote_idempotentUserService_succeeds() {
            // Given: user-service 가 이미 promote 된 기존 userId 를 반환 (idempotent)
            final UUID existingUserId = UUID.randomUUID();
            final UserContext idempotentCtx = registeredContext(existingUserId, false);
            givenOAuthExchangeSuccess();
            givenUserServiceReturns(idempotentCtx);
            when(jwtKeyProperties.accessTtlSeconds()).thenReturn(3600L);
            when(issuer.issueAccess(eq(existingUserId), any(), any(), any())).thenReturn("access-jwt");
            when(issuer.issueRefresh(eq(existingUserId), any())).thenReturn(ISSUED_REFRESH);

            // When
            final OAuthLoginResult result = useCase.login("google", "code", "uri", null);

            // Then
            assertThat(result.response().userId()).isEqualTo(existingUserId);
        }
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private void givenOAuthExchangeSuccess() {
        when(registry.resolve("google")).thenReturn(oauthClient);
        when(oauthClient.exchange(any(), any())).thenReturn(GOOGLE_USER_INFO);
    }

    private void givenUserServiceReturns(final UserContext ctx) {
        when(userServiceClient.promoteOrCreate(any(), any(), any(), any(), any())).thenReturn(ctx);
    }

    private void givenJwtIssuerReturns() {
        when(jwtKeyProperties.accessTtlSeconds()).thenReturn(3600L);
        when(issuer.issueAccess(any(), any(), any(), any())).thenReturn("access-jwt");
        when(issuer.issueRefresh(any(), any())).thenReturn(ISSUED_REFRESH);
    }
}
