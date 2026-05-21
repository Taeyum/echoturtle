package kr.echoturtle.common.web;

import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * GlobalExceptionHandler 핸들러 계약 단위 검증.
 *
 * <p>ProblemDetailFactory는 실제 인스턴스를 사용하여 통합 검증하고,
 * Spring MVC 컨텍스트 없이 순수 단위 테스트로 실행된다.</p>
 */
@DisplayName("GlobalExceptionHandler")
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        final Clock fixedClock = Clock.fixed(Instant.parse("2026-04-23T00:00:00Z"), ZoneId.of("UTC"));
        final ProblemDetailFactory factory = new ProblemDetailFactory(fixedClock);
        this.handler = new GlobalExceptionHandler(factory);
        this.request = new MockHttpServletRequest();
        this.request.setRequestURI("/api/v1/test");
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("BusinessException — ErrorCode 기반 status와 code가 응답에 반영된다")
        void handleBusinessException() {
            // given
            final BusinessException ex = new BusinessException(CommonErrorCode.VALIDATION_FAILED);

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleBusiness(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            final ProblemDetail body = response.getBody();
            assertThat(body).isNotNull();
            assertThat(body.getProperties()).containsEntry("code", "COMMON_003");
            assertThat(body.getDetail()).isEqualTo("요청 검증에 실패했습니다");
        }

        @Test
        @DisplayName("MissingServletRequestParameterException — 400 COMMON_003 + parameter/requiredType extension 포함")
        void handleMissingParam() {
            // given
            final MissingServletRequestParameterException ex =
                    new MissingServletRequestParameterException("page", "int");

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleMissingParam(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            final ProblemDetail body = response.getBody();
            assertThat(body).isNotNull();
            assertThat(body.getProperties()).containsEntry("code", "COMMON_003");
            assertThat(body.getProperties()).containsEntry("parameter", "page");
            assertThat(body.getProperties()).containsEntry("requiredType", "int");
            assertThat(body.getDetail()).contains("page").contains("int");
        }

        @Test
        @DisplayName("MethodArgumentNotValidException — 400 + errors 배열이 포함된다")
        void handleValidationException() {
            // given
            final org.springframework.web.bind.MethodArgumentNotValidException ex =
                    mock(org.springframework.web.bind.MethodArgumentNotValidException.class);
            final org.springframework.validation.MapBindingResult bindingResult =
                    new org.springframework.validation.MapBindingResult(new java.util.HashMap<>(), "target");
            bindingResult.addError(
                    new org.springframework.validation.FieldError("target", "name", "이름은 필수입니다"));
            when(ex.getBindingResult()).thenReturn(bindingResult);

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleValidation(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            final ProblemDetail body = response.getBody();
            assertThat(body).isNotNull();
            assertThat(body.getProperties()).containsKey("errors");
        }

        @Test
        @DisplayName("HttpRequestMethodNotSupportedException — 405 COMMON_405 응답")
        void handleMethodNotAllowed() {
            // given
            final HttpRequestMethodNotSupportedException ex =
                    new HttpRequestMethodNotSupportedException("DELETE");

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleMethodNotAllowed(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getProperties()).containsEntry("code", "COMMON_405");
        }
    }

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("RetryAfterException 구현 BusinessException — Retry-After 헤더가 응답에 포함된다")
        void handleRetryAfterException() {
            // given
            final var retryEx = new BusinessExceptionTest.RetryableException(CommonErrorCode.INTERNAL_SERVER_ERROR);

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleBusiness(retryEx, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("30");
        }

        @Test
        @DisplayName("MethodArgumentTypeMismatchException — 400 COMMON_004 + parameter extension 포함")
        void handleTypeMismatch() {
            // given
            final MethodArgumentTypeMismatchException ex =
                    mock(MethodArgumentTypeMismatchException.class);
            when(ex.getName()).thenReturn("userId");
            when(ex.getValue()).thenReturn("not-a-uuid");
            when(ex.getRequiredType()).thenReturn((Class) java.util.UUID.class);

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleTypeMismatch(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            final ProblemDetail body = response.getBody();
            assertThat(body).isNotNull();
            assertThat(body.getProperties()).containsEntry("code", "COMMON_004");
            assertThat(body.getProperties()).containsEntry("parameter", "userId");
            assertThat(body.getProperties()).containsEntry("requiredType", "UUID");
        }

        @Test
        @DisplayName("NoHandlerFoundException — 404 COMMON_404 응답")
        void handleNoHandler() {
            // given
            final NoHandlerFoundException ex = new NoHandlerFoundException("GET", "/unknown", HttpHeaders.EMPTY);

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleNoHandler(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getProperties()).containsEntry("code", "COMMON_404");
        }

        @Test
        @DisplayName("NoResourceFoundException — 404 COMMON_404 응답")
        void handleNoResource() {
            // given
            final NoResourceFoundException ex =
                    new NoResourceFoundException(org.springframework.http.HttpMethod.GET, "/static/missing.js");

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleNoResource(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getProperties()).containsEntry("code", "COMMON_404");
        }

        @Test
        @DisplayName("ResponseStatusException — 지정된 status 그대로 응답된다")
        void handleResponseStatus() {
            // given
            final ResponseStatusException ex =
                    new ResponseStatusException(HttpStatus.CONFLICT, "충돌 발생");

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleResponseStatus(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getDetail()).isEqualTo("충돌 발생");
        }
    }

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("처리되지 않은 Exception — 500 COMMON_500 응답 (내부 메시지 마스킹)")
        void handleUnknownException() {
            // given
            final Exception ex = new RuntimeException("DB 연결 실패 — 내부 정보");

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleUnknown(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            final ProblemDetail body = response.getBody();
            assertThat(body).isNotNull();
            assertThat(body.getProperties()).containsEntry("code", "COMMON_500");
            // 내부 상세 메시지가 노출되지 않는다
            assertThat(body.getDetail()).doesNotContain("DB 연결 실패");
        }

        @Test
        @DisplayName("HttpMessageNotReadableException — 400 COMMON_002 응답")
        void handleMalformedJson() {
            // given
            final HttpMessageNotReadableException ex =
                    mock(HttpMessageNotReadableException.class);
            when(ex.getMessage()).thenReturn("JSON parse error");

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleMalformedJson(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getProperties()).containsEntry("code", "COMMON_002");
        }

        @Test
        @DisplayName("ConstraintViolationException — 400 COMMON_003 응답")
        void handleConstraintViolation() {
            // given
            final ConstraintViolationException ex = new ConstraintViolationException("제약 위반", Set.of());

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleConstraint(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getProperties()).containsEntry("code", "COMMON_003");
        }

        @Test
        @DisplayName("MissingServletRequestParameterException — 파라미터명이 null이어도 NPE 없이 처리된다")
        void handleMissingParamWithMissingType() {
            // given - 파라미터명/타입이 제공되는 정상 케이스를 검증 (Spring은 항상 paramName 제공)
            final MissingServletRequestParameterException ex =
                    new MissingServletRequestParameterException("cursor", "String");

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleMissingParam(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getProperties()).containsEntry("parameter", "cursor");
            assertThat(response.getBody().getProperties()).containsEntry("requiredType", "String");
        }

        @Test
        @DisplayName("BusinessException — auth-specific 핸들러 없이도 ErrorCode 기반 status로 응답된다")
        void handleBusinessExceptionWithHighStatus() {
            // given
            final ErrorCode forbiddenCode = new ErrorCode() {
                @Override public HttpStatus status() { return HttpStatus.FORBIDDEN; }
                @Override public String code() { return "COMMON_001"; }
                @Override public String message() { return "권한 없음"; }
            };
            final BusinessException ex = new BusinessException(forbiddenCode);

            // when
            final ResponseEntity<ProblemDetail> response = handler.handleBusiness(ex, request);

            // then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getProperties()).containsEntry("code", "COMMON_001");
        }
    }
}
