package kr.echoturtle.monolithicapp.auth.api;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.monolithicapp.auth.application.AuthClaimService;
import kr.echoturtle.monolithicapp.auth.application.LogoutService;
import kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase;
import kr.echoturtle.monolithicapp.auth.application.TokenRefreshUseCase;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@link AuthController} Web 레이어 Slice 테스트 뼈대.
 *
 * <p>GuestSessionFilter·JwtAuthFilter를 excludeFilters로 제외하고
 * 컨트롤러 의존 Bean을 {@link MockitoBean}으로 제공하여
 * Web 레이어 슬라이스 컨텍스트 로딩을 검증한다.</p>
 *
 * <p>{@link RefreshTokenCookieResolver}는 {@link Import}로 명시하며,
 * {@link MeterRegistry}와 {@link AuthCookieFactory}는 내부 설정 클래스에서
 * 실제 구현체({@link SimpleMeterRegistry})와 Mock을 제공하여 의존성을 충족한다.</p>
 *
 * <p>각 엔드포인트 별 assertion은 후속 Story 에서 추가한다.</p>
 *
 * @since 2026-04-25
 */
@WebMvcTest(
        controllers = AuthController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class,
        RefreshTokenCookieResolver.class, AuthControllerSliceTest.SliceTestConfig.class})
@TestPropertySource(properties = {"auth.cookie.enabled=true"})
class AuthControllerSliceTest {

    /**
     * Slice 테스트용 인프라 Bean 설정.
     *
     * <p>MeterRegistry 는 SimpleMeterRegistry 로 제공하여 Counter 등록이 정상 동작하도록 한다.
     * AuthCookieFactory 는 JwtKeyProperties 의존성을 피하기 위해 Mockito Mock 으로 제공한다.</p>
     */
    @Configuration
    static class SliceTestConfig {
        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean
        AuthCookieFactory authCookieFactory() {
            return org.mockito.Mockito.mock(AuthCookieFactory.class);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OAuthLoginUseCase oAuthLoginUseCase;

    @MockitoBean
    private TokenRefreshUseCase tokenRefreshUseCase;

    @MockitoBean
    private LogoutService logoutService;

    @MockitoBean
    private AuthClaimService authClaimService;

    @MockitoBean
    private RefreshTokenCookieResolver refreshTokenCookieResolver;

    @MockitoBean
    private AuthCookieFactory authCookieFactory;

    @Test
    @DisplayName("Slice context 로딩 검증 — 후속 Story에서 엔드포인트 assertion 추가")
    void sliceLoads() {
        // 후속 Story 에서 실제 endpoint 별 assertion 추가
    }
}
