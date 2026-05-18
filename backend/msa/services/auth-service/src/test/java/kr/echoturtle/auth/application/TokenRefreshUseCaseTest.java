package kr.echoturtle.auth.application;

import java.time.Instant;
import java.util.UUID;
import kr.echoturtle.auth.application.dto.TokenRefreshResponse;
import kr.echoturtle.auth.application.dto.TokenRefreshResult;
import kr.echoturtle.auth.domain.AuthErrorCode;
import kr.echoturtle.auth.infrastructure.jwt.IssuedRefresh;
import kr.echoturtle.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.auth.infrastructure.jwt.RefreshClaims;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.auth.infrastructure.persistence.RotateResult;
import kr.echoturtle.auth.infrastructure.user.UserServiceClient;
import kr.echoturtle.auth.infrastructure.user.UserServiceUnavailableException;
import kr.echoturtle.auth.infrastructure.user.UserSnapshotContext;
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
 * TokenRefreshUseCase 단위 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 비율로 작성한다.</p>
 */
@ExtendWith(MockitoExtension.class)
class TokenRefreshUseCaseTest {

    @Mock
    private JwtTokenValidator validator;
    @Mock
    private JwtTokenIssuer issuer;
    @Mock
    private RefreshTokenStore rtStore;
    @Mock
    private JwtKeyProperties jwtKeyProperties;
    @Mock
    private UserServiceClient userServiceClient;

    @InjectMocks
    private TokenRefreshUseCase useCase;

    // ── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: 정상 rotation")
    class HappyPath {

        @Test
        @DisplayName("유효한 Refresh Token 으로 Access/Refresh Token 갱신 성공")
        void happyRefresh_validToken_returnsNewTokens() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));
            final IssuedRefresh newRt = new IssuedRefresh("new-refresh-jwt", newJti, familyId, Instant.now().plusSeconds(1209600));
            final UserSnapshotContext snapshot = new UserSnapshotContext(userId, "USER", "REGISTERED", null);

            when(validator.validateRefresh("valid-token")).thenReturn(claims);
            when(issuer.issueRefresh(userId, familyId)).thenReturn(newRt);
            when(rtStore.rotate(eq(familyId), eq(jti), eq(newJti), eq(userId), any())).thenReturn(RotateResult.ROTATED);
            when(userServiceClient.getSnapshot(userId)).thenReturn(snapshot);
            when(issuer.issueAccess(eq(userId), any(), any(), any())).thenReturn("new-access-jwt");
            when(jwtKeyProperties.accessTtlSeconds()).thenReturn(3600L);

            // When
            final TokenRefreshResult result = useCase.refresh("valid-token");

            // Then
            assertThat(result).isNotNull();
            assertThat(result.newRefreshToken()).isEqualTo("new-refresh-jwt");
            assertThat(result.response().accessToken()).isEqualTo("new-access-jwt");
            assertThat(result.response().tokenType()).isEqualTo("Bearer");
            assertThat(result.response().expiresIn()).isEqualTo(3600L);
        }

        @Test
        @DisplayName("정상 rotation 시 새 Access Token 이 Bearer 타입으로 발급된다")
        void happyRefresh_tokenTypeShouldBeBearer() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));
            final IssuedRefresh newRt = new IssuedRefresh("rt", newJti, familyId, Instant.now().plusSeconds(1209600));
            final UserSnapshotContext snapshot = new UserSnapshotContext(userId, "USER", "REGISTERED", null);

            when(validator.validateRefresh(any())).thenReturn(claims);
            when(issuer.issueRefresh(any(), any())).thenReturn(newRt);
            when(rtStore.rotate(any(), any(), any(), any(), any())).thenReturn(RotateResult.ROTATED);
            when(userServiceClient.getSnapshot(any())).thenReturn(snapshot);
            when(issuer.issueAccess(any(), any(), any(), any())).thenReturn("access");
            when(jwtKeyProperties.accessTtlSeconds()).thenReturn(1800L);

            // When
            final TokenRefreshResult result = useCase.refresh("token");

            // Then
            assertThat(result.response().tokenType()).isEqualTo("Bearer");
        }

        @Test
        @DisplayName("rotation 성공 시 validator 가 1회 호출된다")
        void happyRefresh_validatorCalledOnce() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));
            final IssuedRefresh newRt = new IssuedRefresh("rt", newJti, familyId, Instant.now().plusSeconds(1209600));
            final UserSnapshotContext snapshot = new UserSnapshotContext(userId, "USER", "REGISTERED", null);

            when(validator.validateRefresh("token")).thenReturn(claims);
            when(issuer.issueRefresh(any(), any())).thenReturn(newRt);
            when(rtStore.rotate(any(), any(), any(), any(), any())).thenReturn(RotateResult.ROTATED);
            when(userServiceClient.getSnapshot(any())).thenReturn(snapshot);
            when(issuer.issueAccess(any(), any(), any(), any())).thenReturn("access");
            when(jwtKeyProperties.accessTtlSeconds()).thenReturn(3600L);

            // When
            useCase.refresh("token");

            // Then
            verify(validator).validateRefresh("token");
        }

        @Test
        @DisplayName("rotation 성공 시 user-service snapshot 으로부터 role/accountState 를 조회하여 Access Token 을 발급한다")
        void happyRefresh_accessTokenUsesSnapshotRoleAndAccountState() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));
            final IssuedRefresh newRt = new IssuedRefresh("rt", newJti, familyId, Instant.now().plusSeconds(1209600));
            final UserSnapshotContext snapshot = new UserSnapshotContext(userId, "ADMIN", "REGISTERED", null);

            when(validator.validateRefresh(any())).thenReturn(claims);
            when(issuer.issueRefresh(any(), any())).thenReturn(newRt);
            when(rtStore.rotate(any(), any(), any(), any(), any())).thenReturn(RotateResult.ROTATED);
            when(userServiceClient.getSnapshot(userId)).thenReturn(snapshot);
            when(issuer.issueAccess(any(), any(), any(), any())).thenReturn("access");
            when(jwtKeyProperties.accessTtlSeconds()).thenReturn(3600L);

            // When
            useCase.refresh("token");

            // Then — snapshot 에서 조회한 role=ADMIN, accountState=REGISTERED 로 Access Token 발급
            verify(issuer).issueAccess(eq(userId), eq("ADMIN"), eq("REGISTERED"), isNull());
        }

        @Test
        @DisplayName("rotation 성공 시 기존 familyId 로 새 Refresh Token 을 발급한다")
        void happyRefresh_issuesWithSameFamilyId() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));
            final IssuedRefresh newRt = new IssuedRefresh("rt", newJti, familyId, Instant.now().plusSeconds(1209600));
            final UserSnapshotContext snapshot = new UserSnapshotContext(userId, "USER", "REGISTERED", null);

            when(validator.validateRefresh(any())).thenReturn(claims);
            when(issuer.issueRefresh(userId, familyId)).thenReturn(newRt);
            when(rtStore.rotate(any(), any(), any(), any(), any())).thenReturn(RotateResult.ROTATED);
            when(userServiceClient.getSnapshot(any())).thenReturn(snapshot);
            when(issuer.issueAccess(any(), any(), any(), any())).thenReturn("access");
            when(jwtKeyProperties.accessTtlSeconds()).thenReturn(3600L);

            // When
            useCase.refresh("token");

            // Then
            verify(issuer).issueRefresh(userId, familyId);
        }
    }

    // ── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("INVALID 결과 시 BusinessException 을 던진다")
        void edgeRefresh_invalidResult_throwsException() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));
            final IssuedRefresh newRt = new IssuedRefresh("rt", newJti, familyId, Instant.now().plusSeconds(1209600));

            when(validator.validateRefresh(any())).thenReturn(claims);
            when(issuer.issueRefresh(any(), any())).thenReturn(newRt);
            when(rtStore.rotate(any(), any(), any(), any(), any())).thenReturn(RotateResult.INVALID);

            // When / Then
            assertThatThrownBy(() -> useCase.refresh("token"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode().code())
                            .isEqualTo(AuthErrorCode.REFRESH_TOKEN_REUSE.code()));
        }

        @Test
        @DisplayName("FAMILY_NOT_FOUND 결과 시 BusinessException 을 던진다")
        void edgeRefresh_familyNotFound_throwsException() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));
            final IssuedRefresh newRt = new IssuedRefresh("rt", newJti, familyId, Instant.now().plusSeconds(1209600));

            when(validator.validateRefresh(any())).thenReturn(claims);
            when(issuer.issueRefresh(any(), any())).thenReturn(newRt);
            when(rtStore.rotate(any(), any(), any(), any(), any())).thenReturn(RotateResult.FAMILY_NOT_FOUND);

            // When / Then
            assertThatThrownBy(() -> useCase.refresh("token"))
                    .isInstanceOf(BusinessException.class);
        }

        @Test
        @DisplayName("rotation 실패 시 새 Access Token 발급을 시도하지 않는다")
        void edgeRefresh_rotationFail_noAccessTokenIssue() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));
            final IssuedRefresh newRt = new IssuedRefresh("rt", newJti, familyId, Instant.now().plusSeconds(1209600));

            when(validator.validateRefresh(any())).thenReturn(claims);
            when(issuer.issueRefresh(any(), any())).thenReturn(newRt);
            when(rtStore.rotate(any(), any(), any(), any(), any())).thenReturn(RotateResult.REUSE_DETECTED);

            // When / Then
            assertThatThrownBy(() -> useCase.refresh("token"))
                    .isInstanceOf(BusinessException.class);
            verify(issuer, never()).issueAccess(any(), any(), any(), any());
        }

        @Test
        @DisplayName("snapshot 실패 시 새 Refresh 발급/rotation 을 시도하지 않아 family 상태가 보존된다")
        void edgeRefresh_snapshotFail_noRotation() {
            // Given — snapshot 이 rotation 이전에 호출되어 실패하면 Redis 의 refresh family 가 손상되지 않아야 한다.
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));

            when(validator.validateRefresh(any())).thenReturn(claims);
            when(userServiceClient.getSnapshot(userId)).thenThrow(
                    new UserServiceUnavailableException("user-service 응답 없음 (timeout)"));

            // When / Then
            assertThatThrownBy(() -> useCase.refresh("token"))
                    .isInstanceOf(UserServiceUnavailableException.class);
            verify(issuer, never()).issueRefresh(any(), any());
            verify(rtStore, never()).rotate(any(), any(), any(), any(), any());
            verify(issuer, never()).issueAccess(any(), any(), any(), any());
        }
    }

    // ── Negative Test (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Test: 실패 시나리오")
    class NegativeTest {

        @Test
        @DisplayName("REUSE_DETECTED 시 REFRESH_TOKEN_REUSE 에러 코드로 BusinessException 발생")
        void negative_reuseDetected_throwsReuseException() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));
            final IssuedRefresh newRt = new IssuedRefresh("rt", newJti, familyId, Instant.now().plusSeconds(1209600));

            when(validator.validateRefresh(any())).thenReturn(claims);
            when(issuer.issueRefresh(any(), any())).thenReturn(newRt);
            when(rtStore.rotate(any(), any(), any(), any(), any())).thenReturn(RotateResult.REUSE_DETECTED);

            // When / Then
            assertThatThrownBy(() -> useCase.refresh("stolen-token"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AuthErrorCode.REFRESH_TOKEN_REUSE));
        }

        @Test
        @DisplayName("validator 가 예외를 던지면 그대로 전파된다")
        void negative_validatorThrows_propagatesException() {
            // Given
            when(validator.validateRefresh(any()))
                    .thenThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_SIGNATURE));

            // When / Then
            assertThatThrownBy(() -> useCase.refresh("invalid-token"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AuthErrorCode.REFRESH_TOKEN_SIGNATURE));
        }

        @Test
        @DisplayName("만료된 Refresh Token 에 대해 REFRESH_TOKEN_EXPIRED 예외가 전파된다")
        void negative_expiredToken_throwsExpiredException() {
            // Given
            when(validator.validateRefresh(any()))
                    .thenThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_EXPIRED));

            // When / Then
            assertThatThrownBy(() -> useCase.refresh("expired-token"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AuthErrorCode.REFRESH_TOKEN_EXPIRED));
        }

        @Test
        @DisplayName("snapshot 호출 실패 시 UserServiceUnavailableException 이 전파되고 refresh family 상태는 변경되지 않는다 (fail-closed)")
        void negative_snapshotFails_throwsUnavailableException() {
            // Given — snapshot 실패는 rotation 이전이므로 Redis 의 jti/family 상태가 갱신되지 않아야 한다.
            final UUID userId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(userId, jti, familyId, Instant.now(), Instant.now().plusSeconds(3600));

            when(validator.validateRefresh(any())).thenReturn(claims);
            when(userServiceClient.getSnapshot(userId)).thenThrow(
                    new UserServiceUnavailableException("user-service 응답 없음 (404)"));

            // When / Then
            assertThatThrownBy(() -> useCase.refresh("valid-token"))
                    .isInstanceOf(UserServiceUnavailableException.class)
                    .hasMessageContaining("user-service");
            verify(issuer, never()).issueRefresh(any(), any());
            verify(rtStore, never()).rotate(any(), any(), any(), any(), any());
            verify(issuer, never()).issueAccess(any(), any(), any(), any());
        }
    }
}
