package kr.echoturtle.monolithicapp.common.api;

import java.time.Clock;
import java.util.UUID;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * UUID PathVariable 타입 불일치 시 400 ProblemDetail 응답을 검증한다.
 *
 * <p>비 UUID 문자열이 {@code @PathVariable UUID} 파라미터로 전달되면
 * {@link GlobalExceptionHandler#handleTypeMismatch} 가 HTTP 400 을 반환하고,
 * 기존 catch-all 500 핸들러에 흡수되지 않음을 보장한다.</p>
 *
 * @since 2026-05-07
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MethodArgumentTypeMismatchException → 400 ProblemDetail 응답 검증")
class MethodArgumentTypeMismatchHandlerTest {

    /** UUID PathVariable 을 받는 테스트 전용 컨트롤러. */
    @RestController
    @RequestMapping("/api/v1/test-resources")
    static class UuidResourceStubController {

        @GetMapping("/{id}")
        public String findById(@PathVariable UUID id) {
            return id.toString();
        }

        @DeleteMapping("/{id}")
        public void deleteById(@PathVariable UUID id) {
        }
    }

    @Mock
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        final ProblemDetailFactory factory = new ProblemDetailFactory(Clock.systemUTC());
        this.mockMvc = MockMvcBuilders
                .standaloneSetup(new UuidResourceStubController())
                .setControllerAdvice(new GlobalExceptionHandler(factory, this.expireRefreshCookieProvider))
                .build();
    }

    // -------------------------------------------------------------------------
    // Happy Path: 유효한 UUID 는 정상 처리
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Happy Path: 유효한 UUID PathVariable 은 정상 처리된다")
    class HappyPath {

        @Test
        @DisplayName("유효한 UUID 로 GET 요청 시 200 을 반환한다")
        void validUuid_get_returns200() throws Exception {
            // Given
            final String validUuid = UUID.randomUUID().toString();

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + validUuid))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("유효한 UUID 로 DELETE 요청 시 200 을 반환한다")
        void validUuid_delete_returns200() throws Exception {
            // Given
            final String validUuid = UUID.randomUUID().toString();

            // When & Then
            mockMvc.perform(delete("/api/v1/test-resources/" + validUuid))
                    .andExpect(status().isOk());
        }
    }

    // -------------------------------------------------------------------------
    // Edge Case: 경계 입력값 — UUID 유사 형식
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Edge Case: UUID 유사 형식 입력값을 400 으로 처리한다")
    class EdgeCase {

        @Test
        @DisplayName("하이픈 누락 UUID 형식은 400 을 반환한다")
        void uuidWithoutHyphens_returns400() throws Exception {
            // Given — 하이픈이 없는 32자 hex 문자열 (UUID 형식 아님)
            final String noHyphenUuid = "550e8400e29b41d4a716446655440000";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + noHyphenUuid))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("빈 문자열 대신 단일 공백 경로는 404 로 처리된다 (PathVariable 미매핑)")
        void spacePath_returns404() throws Exception {
            // Given — PathVariable 이 없는 경로 → NoHandlerFoundException (404 반환)

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("비 UUID 문자열 입력 시 응답 Content-Type 이 application/problem+json 이다")
        void invalidInput_contentTypeIsProblemJson() throws Exception {
            // Given
            final String invalidId = "not-a-uuid";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
    }

    // -------------------------------------------------------------------------
    // Negative Test: 잘못된 형식 → 400 ProblemDetail
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative Test: 잘못된 UUID 형식은 400 ProblemDetail 로 응답한다")
    class NegativeCase {

        @Test
        @DisplayName("비 UUID 문자열로 GET 요청 시 400 을 반환한다")
        void nonUuidString_get_returns400() throws Exception {
            // Given
            final String invalidId = "not-a-uuid";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("비 UUID 문자열로 DELETE 요청 시 400 을 반환한다")
        void nonUuidString_delete_returns400() throws Exception {
            // Given
            final String invalidId = "invalid-id-value";

            // When & Then
            mockMvc.perform(delete("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("응답 ProblemDetail 의 status 필드가 400 이다")
        void invalidUuid_statusField400() throws Exception {
            // Given
            final String invalidId = "not-a-uuid";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        @Test
        @DisplayName("응답 ProblemDetail 의 title 필드가 존재한다")
        void invalidUuid_titleExists() throws Exception {
            // Given
            final String invalidId = "not-a-uuid";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.title").exists())
                    .andExpect(jsonPath("$.title").isNotEmpty());
        }

        @Test
        @DisplayName("응답 ProblemDetail 의 detail 필드가 존재하고 비어있지 않다")
        void invalidUuid_detailExistsAndNotEmpty() throws Exception {
            // Given
            final String invalidId = "not-a-uuid";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").exists())
                    .andExpect(jsonPath("$.detail").isNotEmpty());
        }

        @Test
        @DisplayName("응답 ProblemDetail 의 detail 에 파라미터명 'id' 가 포함된다")
        void invalidUuid_detailContainsParamName() throws Exception {
            // Given
            final String invalidId = "not-a-uuid";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("id")));
        }

        @Test
        @DisplayName("응답 ProblemDetail 의 detail 에 입력값이 포함된다")
        void invalidUuid_detailContainsInputValue() throws Exception {
            // Given
            final String invalidId = "not-a-uuid";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(
                            org.hamcrest.Matchers.containsString(invalidId)));
        }

        @Test
        @DisplayName("응답 ProblemDetail 의 parameter extension 필드가 'id' 이다")
        void invalidUuid_parameterExtensionFieldIsId() throws Exception {
            // Given
            final String invalidId = "not-a-uuid";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.parameter").value("id"));
        }

        @Test
        @DisplayName("응답 ProblemDetail 의 requiredType extension 필드가 'UUID' 이다")
        void invalidUuid_requiredTypeExtensionFieldIsUuid() throws Exception {
            // Given
            final String invalidId = "not-a-uuid";

            // When & Then
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.requiredType").value("UUID"));
        }

        @Test
        @DisplayName("비 UUID 입력이 catch-all 500 핸들러에 흡수되지 않는다")
        void invalidUuid_notAbsorbedByCatchAll500() throws Exception {
            // Given
            final String invalidId = "clearly-not-a-uuid";

            // When & Then — 500 이 아닌 400 이어야 한다
            mockMvc.perform(get("/api/v1/test-resources/" + invalidId))
                    .andExpect(status().isBadRequest())
                    .andExpect(status().is4xxClientError());
        }
    }
}
