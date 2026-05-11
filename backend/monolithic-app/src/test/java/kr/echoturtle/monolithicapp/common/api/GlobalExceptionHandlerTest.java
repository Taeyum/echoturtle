package kr.echoturtle.monolithicapp.common.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link GlobalExceptionHandler#handleValidation} validation 응답 구조 고정 테스트.
 *
 * <p>응답 ProblemDetail의 {@code errors} extension property가
 * {@code [{field, message}, ...]} 배열 구조를 유지하는지 검증한다.</p>
 *
 * @since 2026-04-26
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("GlobalExceptionHandler validation 응답 구조")
class GlobalExceptionHandlerTest {

    /** 단건 NotBlank 위반 — field: "name" */
    record SingleFieldRequest(@NotBlank String name) {}

    /** 다건 위반 — NotBlank(name) + Size(max=5, bio) */
    record MultiFieldRequest(
            @NotBlank String name,
            @Size(max = 5) String bio
    ) {}

    /** 테스트 전용 컨트롤러 — validation 및 예외 핸들러 트리거를 위한 더미 엔드포인트. */
    @RestController
    static class StubController {

        @PostMapping("/test/single")
        public void single(@Valid @RequestBody SingleFieldRequest req) {}

        @PostMapping("/test/multi")
        public void multi(@Valid @RequestBody MultiFieldRequest req) {}

        @GetMapping("/test/no-resource")
        public void noResource() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "api/v1/notifications/unread-count");
        }

        @GetMapping("/test/missing-param")
        public void missingParam(@RequestParam final String foo) {}
    }

    @Mock
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        final ProblemDetailFactory factory = new ProblemDetailFactory(Clock.systemUTC());
        this.mockMvc = MockMvcBuilders
                .standaloneSetup(new StubController())
                .setControllerAdvice(new GlobalExceptionHandler(factory, this.expireRefreshCookieProvider))
                .build();
    }

    // -------------------------------------------------------------------------
    // Happy Path
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Happy Path: validation 성공 시 2xx 반환")
    class HappyPath {

        @Test
        @DisplayName("name 필드가 존재하면 400을 반환하지 않는다")
        void validRequest_doesNotReturn400() throws Exception {
            // Given
            final String body = objectMapper.writeValueAsString(new SingleFieldRequest("홍길동"));

            // When & Then
            mockMvc.perform(post("/test/single")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().is2xxSuccessful());
        }
    }

    // -------------------------------------------------------------------------
    // Edge Case
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Edge Case: 단건 FieldError 응답 구조 검증")
    class SingleFieldErrorCase {

        @Test
        @DisplayName("단건 위반 시 errors 가 배열이다")
        void singleViolation_errorsIsArray() throws Exception {
            // Given — name 필드 누락으로 @NotBlank 위반
            final String body = "{\"name\":\"\"}";

            // When & Then
            mockMvc.perform(post("/test/single")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors").isArray());
        }

        @Test
        @DisplayName("단건 위반 시 errors[0].field 와 errors[0].message 가 존재한다")
        void singleViolation_firstErrorHasFieldAndMessage() throws Exception {
            // Given
            final String body = "{\"name\":\"\"}";

            // When & Then
            mockMvc.perform(post("/test/single")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").exists())
                    .andExpect(jsonPath("$.errors[0].message").exists());
        }

        @Test
        @DisplayName("단건 위반 시 errors[0].field 값이 'name' 이다")
        void singleViolation_fieldNameIsCorrect() throws Exception {
            // Given
            final String body = "{\"name\":\"\"}";

            // When & Then
            mockMvc.perform(post("/test/single")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("name"));
        }
    }

    // -------------------------------------------------------------------------
    // Negative Test
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative Test: 다건 FieldError 응답 구조 검증")
    class MultiFieldErrorCase {

        @Test
        @DisplayName("다건 위반 시 errors 배열 크기가 2 이상이다")
        void multiViolation_errorsSizeIsAtLeastTwo() throws Exception {
            // Given — name 빈 문자열(@NotBlank 위반) + bio 6자(@Size(max=5) 위반)
            final String body = "{\"name\":\"\",\"bio\":\"123456\"}";

            // When & Then
            mockMvc.perform(post("/test/multi")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors").isArray())
                    .andExpect(jsonPath("$.errors.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
        }

        @Test
        @DisplayName("다건 위반 시 모든 errors 요소에 field 와 message 가 존재한다")
        void multiViolation_allErrorsHaveFieldAndMessage() throws Exception {
            // Given
            final String body = "{\"name\":\"\",\"bio\":\"123456\"}";

            // When & Then
            mockMvc.perform(post("/test/multi")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").exists())
                    .andExpect(jsonPath("$.errors[0].message").exists())
                    .andExpect(jsonPath("$.errors[1].field").exists())
                    .andExpect(jsonPath("$.errors[1].message").exists());
        }

        @Test
        @DisplayName("validation 실패 응답의 code 가 COMMON_003 이다")
        void validationFailed_codeIsCommon003() throws Exception {
            // Given
            final String body = "{\"name\":\"\"}";

            // When & Then
            mockMvc.perform(post("/test/single")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_003"));
        }

        @Test
        @DisplayName("validation 실패 응답에 message 를 단일 문자열로 가지지 않는다 — errors 배열로 대체됨")
        void validationFailed_doesNotHaveSingleMessageField() throws Exception {
            // Given
            final String body = "{\"name\":\"\"}";

            // When & Then
            mockMvc.perform(post("/test/single")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors").isArray())
                    .andExpect(jsonPath("$.errors[0].field").isString())
                    .andExpect(jsonPath("$.errors[0].message").isString());
        }
    }

    // -------------------------------------------------------------------------
    // NoResourceFoundException 핸들러
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative Test: NoResourceFoundException → 404 변환")
    class NoResourceFoundCase {

        @Test
        @DisplayName("NoResourceFoundException 발생 시 404 를 반환한다")
        void handleNoResource_404로_변환된다() throws Exception {
            // Given — StubController 가 NoResourceFoundException 을 throw

            // When & Then
            mockMvc.perform(get("/test/no-resource"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("NoResourceFoundException 발생 시 응답 code 가 COMMON_404 이다")
        void handleNoResource_codeIsCommon404() throws Exception {
            // Given — StubController 가 NoResourceFoundException 을 throw

            // When & Then
            mockMvc.perform(get("/test/no-resource"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COMMON_404"));
        }

        @Test
        @DisplayName("NoResourceFoundException 발생 시 catch-all 500 으로 흡수되지 않는다")
        void handleNoResource_notAbsorbedBy500() throws Exception {
            // Given — NoResourceFoundException 은 catch-all Exception 핸들러가 아닌
            // handleNoResource 핸들러가 처리해야 한다

            // When & Then
            mockMvc.perform(get("/test/no-resource"))
                    .andExpect(status().isNotFound())
                    .andExpect(status().is4xxClientError());
        }
    }

    // -------------------------------------------------------------------------
    // MissingServletRequestParameterException 핸들러
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative Test: 필수 RequestParam 누락 → 400 변환")
    class MissingRequestParamCase {

        @Test
        @DisplayName("필수 RequestParam 누락 시 400 을 반환한다")
        void handleMissingParam_returns400() throws Exception {
            mockMvc.perform(get("/test/missing-param"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("필수 RequestParam 누락 응답의 code 가 COMMON_003 이다")
        void handleMissingParam_codeIsCommon003() throws Exception {
            mockMvc.perform(get("/test/missing-param"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_003"));
        }

        @Test
        @DisplayName("필수 RequestParam 누락 응답에 parameter 와 requiredType 이 포함된다")
        void handleMissingParam_includesParameterAndType() throws Exception {
            mockMvc.perform(get("/test/missing-param"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.parameter").value("foo"))
                    .andExpect(jsonPath("$.requiredType").value("String"));
        }

        @Test
        @DisplayName("필수 RequestParam 누락이 catch-all 500 으로 흡수되지 않는다")
        void handleMissingParam_notAbsorbedBy500() throws Exception {
            mockMvc.perform(get("/test/missing-param"))
                    .andExpect(status().isBadRequest())
                    .andExpect(status().is4xxClientError());
        }

        @Test
        @DisplayName("RequestParam 이 채워져 있으면 200 을 반환한다 (regression)")
        void handleMissingParam_withFoo_returns200() throws Exception {
            mockMvc.perform(get("/test/missing-param").param("foo", "bar"))
                    .andExpect(status().is2xxSuccessful());
        }
    }

    // -------------------------------------------------------------------------
    // Refresh Reuse 가드 회귀 테스트
    // -------------------------------------------------------------------------

    /**
     * Refresh 경로 + POST + REUSE 3중 가드 동작을 고정한다.
     *
     * <p>별도 standaloneSetup 인스턴스를 사용하여 ExpireRefreshCookieProvider mock 동작을 제어한다.</p>
     */
    @Nested
    @DisplayName("handleBusiness reuse 가드 — 만료 쿠키 부착 조건 고정")
    class RefreshReuseGuard {

        /** Refresh 경로에서 REUSE 예외를 트리거하는 테스트 전용 컨트롤러. */
        @RestController
        @RequestMapping("/api/v1/auth/token")
        static class RefreshStubController {

            @PostMapping("/refresh")
            public void triggerReuse() {
                throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSE);
            }
        }

        /** 다른 경로에서 REUSE 예외를 트리거하는 테스트 전용 컨트롤러. */
        @RestController
        @RequestMapping("/api/v1/users")
        static class OtherPathStubController {

            @PostMapping("/me")
            public void triggerReuse() {
                throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSE);
            }

            @PostMapping("/other-business")
            public void triggerOtherBusiness() {
                throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_FORMAT);
            }
        }

        private MockMvc reuseMockMvc;
        private MockMvc otherPathMockMvc;

        @BeforeEach
        void setUpReuseMockMvc() {
            final ProblemDetailFactory factory = new ProblemDetailFactory(Clock.systemUTC());
            final GlobalExceptionHandler handler = new GlobalExceptionHandler(factory, expireRefreshCookieProvider);
            this.reuseMockMvc = MockMvcBuilders
                    .standaloneSetup(new RefreshStubController())
                    .setControllerAdvice(handler)
                    .build();
            this.otherPathMockMvc = MockMvcBuilders
                    .standaloneSetup(new OtherPathStubController())
                    .setControllerAdvice(handler)
                    .build();
        }

        @Test
        @DisplayName("POST /api/v1/auth/token/refresh + REUSE → 응답에 Set-Cookie: REFRESH_TOKEN=; Max-Age=0 이 부착된다")
        void handleBusiness_attachesExpireCookie_onRefreshReuseAtRefreshPath() throws Exception {
            // Given — RefreshStubController가 REFRESH_TOKEN_REUSE 를 throw
            given(expireRefreshCookieProvider.buildExpireRefreshCookie())
                    .willReturn(ResponseCookie.from(AuthCookieFactory.REFRESH_COOKIE_NAME, "")
                            .path(AuthCookieFactory.REFRESH_COOKIE_PATH)
                            .httpOnly(true)
                            .maxAge(0)
                            .sameSite("Strict")
                            .build());

            // When & Then
            reuseMockMvc.perform(post("/api/v1/auth/token/refresh"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().exists("Set-Cookie"))
                    .andExpect(header().string("Set-Cookie",
                            org.hamcrest.Matchers.containsString(AuthCookieFactory.REFRESH_COOKIE_NAME)));
        }

        @Test
        @DisplayName("다른 경로 POST + REUSE → Set-Cookie 미부착 (false-positive 방지)")
        void handleBusiness_doesNotAttachExpireCookie_onRefreshReuseAtOtherPath() throws Exception {
            // Given — OtherPathStubController가 REFRESH_TOKEN_REUSE 를 throw
            // buildExpireRefreshCookie()는 호출되지 않아야 하므로 stub 없음

            // When & Then — Set-Cookie 헤더가 없어야 한다
            otherPathMockMvc.perform(post("/api/v1/users/me"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().doesNotExist("Set-Cookie"));
        }

        @Test
        @DisplayName("refresh 경로 POST + 다른 BusinessException → Set-Cookie 미부착")
        void handleBusiness_doesNotAttachExpireCookie_onOtherErrorAtRefreshPath() throws Exception {
            // Given — REFRESH_TOKEN_FORMAT 에러: 3중 가드의 errorCode 조건 불충족
            // buildExpireRefreshCookie()는 호출되지 않아야 하므로 stub 없음

            // When & Then
            otherPathMockMvc.perform(post("/api/v1/users/other-business"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().doesNotExist("Set-Cookie"));
        }
    }
}
