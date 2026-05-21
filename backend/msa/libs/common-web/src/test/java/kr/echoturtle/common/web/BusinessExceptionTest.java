package kr.echoturtle.common.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BusinessException 생성자 계약 검증.
 */
@DisplayName("BusinessException")
class BusinessExceptionTest {

    private static final ErrorCode SAMPLE_CODE = new ErrorCode() {
        @Override
        public HttpStatus status() {
            return HttpStatus.BAD_REQUEST;
        }

        @Override
        public String code() {
            return "TEST_001";
        }

        @Override
        public String message() {
            return "테스트 오류";
        }
    };

    /** RetryAfterException 구현 테스트용 하위 클래스. */
    static class RetryableException extends BusinessException implements RetryAfterException {
        RetryableException(final ErrorCode errorCode) {
            super(errorCode);
        }

        @Override
        public int getRetryAfterSeconds() {
            return 30;
        }
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("ErrorCode 단일 생성자 — errorCode와 기본 메시지가 설정된다")
        void constructWithErrorCodeOnly() {
            // given & when
            final BusinessException ex = new BusinessException(SAMPLE_CODE);

            // then
            assertThat(ex.getErrorCode()).isSameAs(SAMPLE_CODE);
            assertThat(ex.getMessage()).isEqualTo("테스트 오류");
        }

        @Test
        @DisplayName("ErrorCode + 상세 메시지 생성자 — errorCode는 원본, 메시지는 override된다")
        void constructWithDetailMessage() {
            // given
            final String detail = "상세 설명";

            // when
            final BusinessException ex = new BusinessException(SAMPLE_CODE, detail);

            // then
            assertThat(ex.getErrorCode()).isSameAs(SAMPLE_CODE);
            assertThat(ex.getMessage()).isEqualTo(detail);
        }

        @Test
        @DisplayName("ErrorCode + cause 생성자 — cause가 포함된다")
        void constructWithCause() {
            // given
            final RuntimeException cause = new RuntimeException("원인");

            // when
            final BusinessException ex = new BusinessException(SAMPLE_CODE, cause);

            // then
            assertThat(ex.getErrorCode()).isSameAs(SAMPLE_CODE);
            assertThat(ex.getCause()).isSameAs(cause);
            assertThat(ex.getMessage()).isEqualTo("테스트 오류");
        }
    }

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("CommonErrorCode enum을 ErrorCode로 사용할 수 있다")
        void useCommonErrorCodeAsErrorCode() {
            // given & when
            final BusinessException ex = new BusinessException(CommonErrorCode.VALIDATION_FAILED);

            // then
            assertThat(ex.getErrorCode().code()).isEqualTo("COMMON_003");
            assertThat(ex.getErrorCode().status()).isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        @DisplayName("상세 메시지가 빈 문자열이어도 예외가 생성된다")
        void detailMessageCanBeEmpty() {
            // given & when
            final BusinessException ex = new BusinessException(SAMPLE_CODE, "");

            // then
            assertThat(ex.getMessage()).isEmpty();
        }

        @Test
        @DisplayName("BusinessException은 RuntimeException을 상속한다")
        void isRuntimeException() {
            // given & when
            final BusinessException ex = new BusinessException(SAMPLE_CODE);

            // then
            assertThat(ex).isInstanceOf(RuntimeException.class);
        }

        @Test
        @DisplayName("RetryAfterException 구현 하위 클래스 — instanceof 판별과 getRetryAfterSeconds 계약이 동작한다")
        void retryAfterImplementation() {
            // given & when
            final RetryableException ex = new RetryableException(SAMPLE_CODE);

            // then
            assertThat(ex).isInstanceOf(BusinessException.class);
            assertThat(ex).isInstanceOf(RetryAfterException.class);
            assertThat(ex.getRetryAfterSeconds()).isEqualTo(30);
        }
    }

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("기본 BusinessException은 RetryAfterException이 아니다")
        void basicExceptionIsNotRetryAfter() {
            // given & when
            final BusinessException ex = new BusinessException(SAMPLE_CODE);

            // then
            assertThat(ex).isNotInstanceOf(RetryAfterException.class);
        }

        @Test
        @DisplayName("ErrorCode의 메시지가 그대로 RuntimeException 메시지로 설정된다")
        void errorCodeMessagePropagation() {
            // given
            final ErrorCode code = new ErrorCode() {
                @Override
                public HttpStatus status() {
                    return HttpStatus.INTERNAL_SERVER_ERROR;
                }

                @Override
                public String code() {
                    return "CUSTOM_999";
                }

                @Override
                public String message() {
                    return "커스텀 에러";
                }
            };

            // when
            final BusinessException ex = new BusinessException(code);

            // then
            assertThat(ex.getMessage()).isEqualTo("커스텀 에러");
            assertThat(ex.getErrorCode().status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        }

        @Test
        @DisplayName("detailMessage 생성자는 errorCode.message()를 사용하지 않는다")
        void detailMessageOverridesErrorCodeMessage() {
            // given
            final String customDetail = "디버그용 상세 메시지";

            // when
            final BusinessException ex = new BusinessException(SAMPLE_CODE, customDetail);

            // then
            assertThat(ex.getMessage()).isNotEqualTo(SAMPLE_CODE.message());
            assertThat(ex.getMessage()).isEqualTo(customDetail);
        }
    }
}
