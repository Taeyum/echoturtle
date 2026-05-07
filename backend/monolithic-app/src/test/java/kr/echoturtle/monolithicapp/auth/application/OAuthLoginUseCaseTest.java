package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.api.dto.OAuthLoginRequest;
import kr.echoturtle.monolithicapp.auth.application.dto.OAuthLoginResult;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.IssuedRefresh;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.monolithicapp.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.domain.UserCreationOutcome;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

/**
 * {@link OAuthLoginUseCase}의 {@code isNewUser} 판정 로직을 검증하는 단위 테스트.
 *
 * <p>sealed {@link UserCreationOutcome} 의 3가지 variant(NewlyCreated / PromotedFromGuest / LoggedInExisting)
 * 별 {@code isNewUser} 반환값을 검증한다.
 * F-3 버그 수정(기존 회원 재로그인 시 {@code isNewUser=false} 반환) 회귀 방지가 핵심 목적이다.
 * 외부 의존성(OAuth 서버, DB, Redis)은 모두 Mockito로 대체한다.</p>
 *
 * @since 2026-04-25
 */
@ExtendWith(MockitoExtension.class)
class OAuthLoginUseCaseTest {

    @Mock
    private OAuthClientRegistry registry;

    @Mock
    private OAuthClient oAuthClient;

    @Mock
    private UserService userService;

    @Mock
    private JwtTokenIssuer issuer;

    @Mock
    private RefreshTokenStore rtStore;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private JwtKeyProperties jwtKeyProperties;

    @InjectMocks
    private OAuthLoginUseCase useCase;

    private static final String PROVIDER = "GOOGLE";
    private static final String EXTERNAL_ID = "ext-123";
    private static final String EMAIL = "u@example.com";
    private static final String NICKNAME = "테스트유저";
    private static final String ACCESS_TOKEN = "access-jwt-token";

    /**
     * 공통 OAuthUserInfo stub을 설정한다.
     */
    private void stubOAuthExchange() {
        given(this.registry.resolve(PROVIDER)).willReturn(this.oAuthClient);
        given(this.oAuthClient.exchange(any(), any()))
                .willReturn(new OAuthUserInfo(PROVIDER, EXTERNAL_ID, EMAIL, NICKNAME, null));
    }

    /**
     * 공통 JWT 발급 stub을 설정한다.
     */
    private void stubJwtIssue(final UUID userId) {
        final UUID familyId = UUID.randomUUID();
        final UUID jti = UUID.randomUUID();
        final IssuedRefresh issuedRefresh = new IssuedRefresh(
                "refresh-jwt-token", jti, familyId, Instant.now().plusSeconds(86400));
        given(this.issuer.issueAccess(eq(userId), any(), any(), any())).willReturn(ACCESS_TOKEN);
        given(this.issuer.issueRefresh(eq(userId), any())).willReturn(issuedRefresh);
        given(this.jwtKeyProperties.accessTtlSeconds()).willReturn(3600L);
    }

    /**
     * 테스트용 UserResponse fixture를 생성한다.
     */
    private UserResponse buildUserResponse(final UUID userId, final Instant promotedAt) {
        return new UserResponse(
                userId,
                "REGISTERED",
                "USER",
                null,
                EMAIL,
                NICKNAME,
                null,
                promotedAt,
                null,
                Instant.now(),
                OffsetDateTime.now()
        );
    }

    /**
     * 테스트용 OAuthLoginRequest fixture를 생성한다.
     */
    private OAuthLoginRequest buildRequest() {
        return new OAuthLoginRequest("auth-code", "https://example.com/callback", null);
    }

    @Nested
    @DisplayName("신규 생성 케이스 (NewlyCreated)")
    class NewlyCreatedCase {

        @Test
        @DisplayName("게스트 세션 없이 첫 OAuth 로그인 시 isNewUser=true를 반환한다")
        void newlyCreated_returnsIsNewUserTrue() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UserResponse userResponse = buildUserResponse(userId, Instant.now());
            stubOAuthExchange();
            stubJwtIssue(userId);

            given(userService.findOrCreateOrPromote(
                    eq(EMAIL), eq(NICKNAME), eq(PROVIDER), eq(EXTERNAL_ID), isNull()))
                    .willReturn(new UserCreationOutcome.NewlyCreated(userResponse));

            // When
            final OAuthLoginResult result = useCase.login(PROVIDER, buildRequest(), null);

            // Then
            assertThat(result.response().isNewUser()).isTrue();
            assertThat(result.response().accessToken()).isEqualTo(ACCESS_TOKEN);
            assertThat(result.newRefreshToken()).isNotBlank();
            assertThat(result.invalidateGuestSession()).isFalse();
            verify(userService).findOrCreateOrPromote(
                    eq(EMAIL), eq(NICKNAME), eq(PROVIDER), eq(EXTERNAL_ID), isNull());
        }
    }

    @Nested
    @DisplayName("게스트 승격 케이스 (PromotedFromGuest)")
    class PromotedFromGuestCase {

        @Test
        @DisplayName("게스트 세션 보유 후 OAuth 로그인 시 isNewUser=true를 반환한다")
        void promotedFromGuest_returnsIsNewUserTrue() {
            // Given
            final UUID guestUserId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UserResponse userResponse = buildUserResponse(userId, Instant.now());
            stubOAuthExchange();
            stubJwtIssue(userId);

            given(userService.findOrCreateOrPromote(
                    eq(EMAIL), eq(NICKNAME), eq(PROVIDER), eq(EXTERNAL_ID), eq(guestUserId)))
                    .willReturn(new UserCreationOutcome.PromotedFromGuest(userResponse));

            // When
            final OAuthLoginResult result = useCase.login(PROVIDER, buildRequest(), guestUserId);

            // Then
            assertThat(result.response().isNewUser()).isTrue();
            assertThat(result.invalidateGuestSession()).isTrue();
            assertThat(result.newRefreshToken()).isNotBlank();
            verify(userService).findOrCreateOrPromote(
                    eq(EMAIL), eq(NICKNAME), eq(PROVIDER), eq(EXTERNAL_ID), eq(guestUserId));
        }
    }

    @Nested
    @DisplayName("재로그인 케이스 (LoggedInExisting) — F-3 버그 회귀 방지")
    class ExistingUserReloginCase {

        @Test
        @DisplayName("기존 등록 회원 재로그인 시 isNewUser=false를 반환한다")
        void existingUserRelogin_returnsIsNewUserFalse() {
            // Given: promotedAt 이 null 이 아닌 기존 등록 회원 (sealed 도입 전 boolean 휴리스틱이 오판하던 케이스)
            final UUID userId = UUID.randomUUID();
            final UserResponse userResponse = buildUserResponse(userId, Instant.now().minusSeconds(3600));
            stubOAuthExchange();
            stubJwtIssue(userId);

            given(userService.findOrCreateOrPromote(
                    eq(EMAIL), eq(NICKNAME), eq(PROVIDER), eq(EXTERNAL_ID), isNull()))
                    .willReturn(new UserCreationOutcome.LoggedInExisting(userResponse));

            // When
            final OAuthLoginResult result = useCase.login(PROVIDER, buildRequest(), null);

            // Then
            assertThat(result.response().isNewUser()).isFalse();
            assertThat(result.invalidateGuestSession()).isFalse();
            assertThat(result.newRefreshToken()).isNotBlank();
            verify(userService).findOrCreateOrPromote(
                    eq(EMAIL), eq(NICKNAME), eq(PROVIDER), eq(EXTERNAL_ID), isNull());
        }
    }
}
