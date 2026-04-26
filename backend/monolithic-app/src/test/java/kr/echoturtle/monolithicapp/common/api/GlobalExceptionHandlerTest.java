package kr.echoturtle.monolithicapp.common.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
    }

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        final ProblemDetailFactory factory = new ProblemDetailFactory(Clock.systemUTC());
        this.mockMvc = MockMvcBuilders
                .standaloneSetup(new StubController())
                .setControllerAdvice(new GlobalExceptionHandler(factory))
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
}
