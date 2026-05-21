package kr.echoturtle.auth.application;

import java.time.Instant;
import java.util.UUID;
import kr.echoturtle.auth.domain.AuthErrorCode;
import kr.echoturtle.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.auth.infrastructure.jwt.RefreshClaims;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * LogoutService 단위 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 비율로 작성한다.</p>
 */
@ExtendWith(MockitoExtension.class)
class LogoutServiceTest {

    @Mock
    private JwtTokenValidator validator;
    @Mock
    private RefreshTokenStore rtStore;

    @InjectMocks
    private LogoutService logoutService;

    // ── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: 정상 로그아웃")
    class HappyPath {

        @Test
        @DisplayName("유효한 Refresh Token 으로 family invalidate 성공")
        void happyLogout_validToken_invalidatesFamily() {
            // Given
            final UUID familyId = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(
                    UUID.randomUUID(), UUID.randomUUID(), familyId,
                    Instant.now(), Instant.now().plusSeconds(3600)
            );
            when(validator.validateRefresh("valid-token")).thenReturn(claims);

            // When
            logoutService.logout("valid-token");

            // Then
            verify(rtStore).invalidateFamily(familyId);
        }

        @Test
        @DisplayName("로그아웃 시 validator 가 1회 호출된다")
        void happyLogout_validatorCalledOnce() {
            // Given
            final RefreshClaims claims = new RefreshClaims(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                    Instant.now(), Instant.now().plusSeconds(3600)
            );
            when(validator.validateRefresh(any())).thenReturn(claims);

            // When
            logoutService.logout("token");

            // Then
            verify(validator).validateRefresh("token");
        }

        @Test
        @DisplayName("family invalidate 는 JWT 에서 추출한 familyId 로만 수행된다")
        void happyLogout_invalidateWithExtractedFamilyId() {
            // Given
            final UUID familyId = UUID.randomUUID();
            final UUID wrongFamilyId = UUID.randomUUID();
            final RefreshClaims claims = new RefreshClaims(
                    UUID.randomUUID(), UUID.randomUUID(), familyId,
                    Instant.now(), Instant.now().plusSeconds(3600)
            );
            when(validator.validateRefresh(any())).thenReturn(claims);

            // When
            logoutService.logout("token");

            // Then
            verify(rtStore).invalidateFamily(familyId);
            verify(rtStore, never()).invalidateFamily(wrongFamilyId);
        }
    }

    // ── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("형식 오류 토큰 시 validator 예외가 전파되고 invalidateFamily 는 호출되지 않는다")
        void edgeLogout_invalidFormat_noInvalidate() {
            // Given
            when(validator.validateRefresh(any()))
                    .thenThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_FORMAT));

            // When / Then
            assertThatThrownBy(() -> logoutService.logout("bad-format"))
                    .isInstanceOf(BusinessException.class);
            verify(rtStore, never()).invalidateFamily(any());
        }

        @Test
        @DisplayName("서명 오류 토큰 시 validator 예외가 전파된다")
        void edgeLogout_signatureError_propagatesException() {
            // Given
            when(validator.validateRefresh(any()))
                    .thenThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_SIGNATURE));

            // When / Then
            assertThatThrownBy(() -> logoutService.logout("tampered"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> org.assertj.core.api.Assertions
                            .assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AuthErrorCode.REFRESH_TOKEN_SIGNATURE));
        }

        @Test
        @DisplayName("만료된 토큰 시 REFRESH_TOKEN_EXPIRED 예외가 전파된다")
        void edgeLogout_expiredToken_throwsExpiredException() {
            // Given
            when(validator.validateRefresh(any()))
                    .thenThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_EXPIRED));

            // When / Then
            assertThatThrownBy(() -> logoutService.logout("expired"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> org.assertj.core.api.Assertions
                            .assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AuthErrorCode.REFRESH_TOKEN_EXPIRED));
        }
    }
}
