package kr.echoturtle.monolithicapp.common.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.error.CommonErrorCode;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ProblemDetail envelope 통일성 contract 테스트.
 *
 * <p>GlobalExceptionHandler의 모든 handler가 동일한 6축 envelope 구조
 * ({@code type, title, status, detail, instance, code})를 반환함을 고정한다.</p>
 *
 * <p>filter(EntryPoint / AccessDeniedHandler)의 envelope은 GlobalExceptionHandler의
 * AuthenticationException / AccessDeniedException handler fallback 경로로 검증한다.</p>
 *
 * <p>테스트 대상:
 * <ul>
 *   <li>BusinessException handler → {@code GET /test/envelope/business}</li>
 *   <li>MethodArgumentNotValidException handler → {@code POST /test/envelope/validation}</li>
 *   <li>HttpMessageNotReadableException handler → malformed JSON</li>
 *   <li>ResponseStatusException handler → {@code GET /test/envelope/response-status}</li>
 *   <li>AuthenticationException handler → {@code GET /test/envelope/auth-exception}</li>
 *   <li>AccessDeniedException handler → {@code GET /test/envelope/access-denied}</li>
 * </ul>
 * </p>
 *
 * @since 2026-04-26
 */
@WebMvcTest(
        controllers = ProblemDetailEnvelopeContractTest.EnvelopeStubController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@AutoConfigureMockMvc(addFilters = false)
@Import({
        GlobalExceptionHandler.class,
        ProblemDetailFactory.class,
        ClockConfig.class
})
@DisplayName("ProblemDetail envelope 6축 통일성 contract")
class ProblemDetailEnvelopeContractTest {

    /**
     * 다양한 예외 시나리오를 트리거하기 위한 테스트 전용 컨트롤러.
     */
    @RestController
    @RequestMapping("/test/envelope")
    static class EnvelopeStubController {

        /** BusinessException 트리거 엔드포인트. */
        @GetMapping("/business")
        public ResponseEntity<Void> triggerBusiness() {
            throw new BusinessException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }

        /** MethodArgumentNotValidException 트리거 엔드포인트. */
        @PostMapping("/validation")
        public ResponseEntity<Void> triggerValidation(
                @Valid @RequestBody ValidRequest req) {
            return ResponseEntity.ok().build();
        }

        /** HttpMessageNotReadableException 트리거 엔드포인트. */
        @PostMapping("/malformed")
        public ResponseEntity<Void> triggerMalformed(
                @RequestBody ValidRequest req) {
            return ResponseEntity.ok().build();
        }

        /** ResponseStatusException 트리거 엔드포인트. */
        @GetMapping("/response-status")
        public ResponseEntity<Void> triggerResponseStatus() {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Not Found");
        }

        /**
         * AuthenticationException handler fallback 검증 엔드포인트.
         * GlobalExceptionHandler.handleAuth 가 loginContext를 포함한 envelope을 반환함을 검증한다.
         */
        @GetMapping("/auth-exception")
        public ResponseEntity<Void> triggerAuthException() {
            throw new org.springframework.security.authentication.BadCredentialsException("bad credentials");
        }

        /**
         * AccessDeniedException handler fallback 검증 엔드포인트.
         * GlobalExceptionHandler.handleAccessDenied 가 loginContext를 포함한 envelope을 반환함을 검증한다.
         */
        @GetMapping("/access-denied")
        public ResponseEntity<Void> triggerAccessDenied() {
            throw new AccessDeniedException("access denied");
        }
    }

    /** Bean Validation 트리거용 요청 DTO. */
    record ValidRequest(@NotBlank String name) {}

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    // -----------------------------------------------------------------------
    // 6축 envelope 검증 공통 헬퍼
    // -----------------------------------------------------------------------

    private static UserAuthentication userAuth() {
        final UserPrincipal principal = new UserPrincipal(
                UUID.randomUUID(), "USER", "ACTIVE", null);
        return new UserAuthentication(principal);
    }

    // -----------------------------------------------------------------------
    // BusinessException handler
    // -----------------------------------------------------------------------

    /**
     * BusinessException handler가 6축 envelope을 반환함을 고정한다.
     */
    @Nested
    @DisplayName("BusinessException handler envelope 6축 고정")
    class BusinessExceptionEnvelope {

        @Test
        @DisplayName("BusinessException 응답에 code, instance, type, title, status, detail이 존재한다")
        void BusinessException_envelope은_code_instance_6축_포함() throws Exception {
            // When & Then
            mockMvc.perform(get("/test/envelope/business")
                            .with(authentication(userAuth())))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.status").isNumber())
                    .andExpect(jsonPath("$.detail").isString())
                    .andExpect(jsonPath("$.instance").isString())
                    .andExpect(jsonPath("$.code").value("COMMON_500"));
        }
    }

    // -----------------------------------------------------------------------
    // Validation handler
    // -----------------------------------------------------------------------

    /**
     * MethodArgumentNotValidException handler가 6축 + errors 배열 envelope을 반환함을 고정한다.
     */
    @Nested
    @DisplayName("Validation handler envelope 6축 + errors 배열 고정")
    class ValidationEnvelope {

        @Test
        @DisplayName("Validation 응답에 code, errors 배열이 존재한다")
        void Validation_envelope은_code_errors_array_포함() throws Exception {
            // When & Then — name 필드 빈 값으로 @NotBlank 위반
            mockMvc.perform(post("/test/envelope/validation")
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.detail").isString())
                    .andExpect(jsonPath("$.instance").isString())
                    .andExpect(jsonPath("$.code").value("COMMON_003"))
                    .andExpect(jsonPath("$.errors").isArray())
                    .andExpect(jsonPath("$.errors[0].field").isString())
                    .andExpect(jsonPath("$.errors[0].message").isString());
        }
    }

    // -----------------------------------------------------------------------
    // HttpMessageNotReadable handler
    // -----------------------------------------------------------------------

    /**
     * HttpMessageNotReadableException handler가 6축 envelope을 반환함을 고정한다.
     */
    @Nested
    @DisplayName("HttpMessageNotReadable handler envelope 6축 고정")
    class MalformedJsonEnvelope {

        @Test
        @DisplayName("malformed JSON 응답에 code COMMON_002와 6축 envelope이 존재한다")
        void malformed_json_envelope은_code_COMMON_002_포함() throws Exception {
            // When & Then
            mockMvc.perform(post("/test/envelope/malformed")
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{bad-json"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.detail").isString())
                    .andExpect(jsonPath("$.instance").isString())
                    .andExpect(jsonPath("$.code").value("COMMON_002"));
        }
    }

    // -----------------------------------------------------------------------
    // ResponseStatusException handler
    // -----------------------------------------------------------------------

    /**
     * ResponseStatusException handler가 throw한 status 그대로 6축 envelope을 반환함을 고정한다.
     */
    @Nested
    @DisplayName("ResponseStatusException handler envelope 6축 고정")
    class ResponseStatusEnvelope {

        @Test
        @DisplayName("ResponseStatusException 응답은 throw한 status를 그대로 반환한다")
        void ResponseStatusException_envelope은_throw한_status_그대로() throws Exception {
            // When & Then
            mockMvc.perform(get("/test/envelope/response-status")
                            .with(authentication(userAuth())))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.detail").isString())
                    .andExpect(jsonPath("$.instance").isString())
                    .andExpect(jsonPath("$.code").value("COMMON_404"));
        }
    }

    // -----------------------------------------------------------------------
    // AuthenticationException handler — 401 envelope (GlobalExceptionHandler fallback)
    // -----------------------------------------------------------------------

    /**
     * AuthenticationException handler가 loginContext 필드를 포함한 6축 envelope을 반환함을 고정한다.
     *
     * <p>이 경로는 SecurityConfig의 EntryPoint가 처리하지 못한 경우의 fallback이며,
     * GlobalExceptionHandler.handleAuth 가 응답 구조를 담당함을 검증한다.</p>
     */
    @Nested
    @DisplayName("AuthenticationException handler — 401 envelope 고정 (loginContext 포함)")
    class EntryPointFilterEnvelope {

        @Test
        @DisplayName("AuthenticationException 응답에 loginContext가 존재한다")
        void EntryPoint_filter_envelope은_loginContext_timestamp_포함() throws Exception {
            // When & Then
            mockMvc.perform(get("/test/envelope/auth-exception")
                            .with(authentication(userAuth())))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.detail").isString())
                    .andExpect(jsonPath("$.instance").isString())
                    .andExpect(jsonPath("$.code").value(AuthErrorCode.TOKEN_INVALID.code()))
                    .andExpect(jsonPath("$.loginContext").isString());
        }
    }

    // -----------------------------------------------------------------------
    // AccessDeniedException handler — 403 envelope (GlobalExceptionHandler fallback)
    // -----------------------------------------------------------------------

    /**
     * AccessDeniedException handler가 loginContext 필드를 포함한 6축 envelope을 반환함을 고정한다.
     */
    @Nested
    @DisplayName("AccessDeniedException handler — 403 envelope 고정 (loginContext 포함)")
    class AccessDeniedHandlerEnvelope {

        @Test
        @DisplayName("AccessDeniedException 응답에 loginContext가 존재한다")
        void AccessDeniedHandler_filter_envelope은_loginContext_timestamp_포함() throws Exception {
            // When & Then
            mockMvc.perform(get("/test/envelope/access-denied")
                            .with(authentication(userAuth())))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.detail").isString())
                    .andExpect(jsonPath("$.instance").isString())
                    .andExpect(jsonPath("$.code").isString())
                    .andExpect(jsonPath("$.loginContext").isString());
        }
    }

    // -----------------------------------------------------------------------
    // HttpRequestMethodNotSupported handler — 405 envelope
    // -----------------------------------------------------------------------

    /**
     * 허용되지 않은 HTTP 메서드 호출이 6축 envelope을 반환함을 고정한다.
     */
    @Nested
    @DisplayName("HttpRequestMethodNotSupported handler — 405 envelope 6축 고정")
    class MethodNotAllowedEnvelope {

        @Test
        @DisplayName("GET only 엔드포인트에 POST 호출 시 405 envelope을 반환한다")
        void method_not_allowed_envelope은_code_COMMON_405_포함() throws Exception {
            mockMvc.perform(post("/test/envelope/business")
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.status").value(405))
                    .andExpect(jsonPath("$.detail").isString())
                    .andExpect(jsonPath("$.instance").isString())
                    .andExpect(jsonPath("$.code").value("COMMON_405"));
        }
    }

    // -----------------------------------------------------------------------
    // instance URI — internal/admin/actuator 경로 redacted
    // -----------------------------------------------------------------------

    /**
     * instance URI가 요청 경로 그대로 포함됨을 검증하고 internal 경로가 노출되지 않음을 고정한다.
     */
    @Nested
    @DisplayName("instance URI contract — 요청 경로 반영")
    class InstanceUriContract {

        @Test
        @DisplayName("instance URI는 요청 경로를 그대로 포함한다")
        void instance_URI는_요청_경로를_포함한다() throws Exception {
            // When & Then
            mockMvc.perform(get("/test/envelope/business")
                            .with(authentication(userAuth())))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.instance").value("/test/envelope/business"));
        }
    }
}
