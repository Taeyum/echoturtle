package kr.echoturtle.engagement.api.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link CreateRaidRequest} Bean Validation 단위 테스트.
 *
 * <p>Jakarta Validator 를 직접 사용하여 HTTP 레이어 없이 제약 검증을 수행한다.</p>
 */
@DisplayName("CreateRaidRequest 유효성 검증 단위 테스트")
class CreateRaidRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 유효한 요청")
    class HappyPath {

        @Test
        @DisplayName("필수 필드만 채운 최소 유효 요청 — 위반 없음")
        void validate_minimumValidRequest_noViolations() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목",
                    null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);

            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("모든 필드 채운 최대 유효 요청 — 위반 없음")
        void validate_fullValidRequest_noViolations() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "테스트 레이드 제목",
                    "설명".repeat(5),
                    "테스트 장소",
                    37.5665,
                    126.9780,
                    30,
                    OffsetDateTime.now().plusDays(1),
                    OffsetDateTime.now().plusDays(2)
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);

            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("isScheduleWindowValid — scheduledAt < endAt 이면 true")
        void isScheduleWindowValid_scheduledBeforeEnd_returnsTrue() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1),
                    OffsetDateTime.now().plusDays(2)
            );

            assertThat(req.isScheduleWindowValid()).isTrue();
        }

        @Test
        @DisplayName("isScheduleWindowValid — endAt 이 null 이면 true (단일 필드 검증만)")
        void isScheduleWindowValid_endAtNull_returnsTrue() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            assertThat(req.isScheduleWindowValid()).isTrue();
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 검증")
    class EdgeCase {

        @Test
        @DisplayName("title 120자 — 위반 없음")
        void validate_titleExact120Chars_noViolations() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "A".repeat(120),
                    null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            assertThat(validator.validate(req)).isEmpty();
        }

        @Test
        @DisplayName("title 121자 — @Size 위반")
        void validate_title121Chars_sizeViolation() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "A".repeat(121),
                    null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);
            assertThat(violations).anySatisfy(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("title"));
        }

        @Test
        @DisplayName("capacity = 1 — @Min 경계 통과")
        void validate_capacityMin_noViolations() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, 1,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            assertThat(validator.validate(req)).isEmpty();
        }

        @Test
        @DisplayName("capacity = 500 — @Max 경계 통과")
        void validate_capacityMax_noViolations() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, 500,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            assertThat(validator.validate(req)).isEmpty();
        }

        @Test
        @DisplayName("locationLat = 90.0 — @DecimalMax 경계 통과")
        void validate_latMax_noViolations() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, 90.0, null, null,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            assertThat(validator.validate(req)).isEmpty();
        }

        @Test
        @DisplayName("isScheduleWindowValid — scheduledAt 과 endAt 동일 시각 이면 false")
        void isScheduleWindowValid_sameDatetime_returnsFalse() {
            final OffsetDateTime same = OffsetDateTime.now().plusDays(1);
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, null, same, same
            );

            assertThat(req.isScheduleWindowValid()).isFalse();
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 검증 실패 케이스")
    class NegativeCase {

        @Test
        @DisplayName("title null — @NotBlank 위반")
        void validate_titleNull_notBlankViolation() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    null, null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);
            assertThat(violations).anySatisfy(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("title"));
        }

        @Test
        @DisplayName("title 빈 문자열 — @NotBlank 위반")
        void validate_titleBlank_notBlankViolation() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "  ", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);
            assertThat(violations).anySatisfy(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("title"));
        }

        @Test
        @DisplayName("scheduledAt null — @NotNull 위반")
        void validate_scheduledAtNull_notNullViolation() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, null, null, null
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);
            assertThat(violations).anySatisfy(v ->
                    assertThat(v.getPropertyPath().toString()).isEqualTo("scheduledAt"));
        }

        @Test
        @DisplayName("scheduledAt 과거 시각 — @Future 위반")
        void validate_scheduledAtPast_futureViolation() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, null,
                    OffsetDateTime.now().minusDays(1),
                    null
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);
            assertThat(violations).anySatisfy(v ->
                    assertThat(v.getPropertyPath().toString()).isEqualTo("scheduledAt"));
        }

        @Test
        @DisplayName("capacity = 0 — @Min 위반")
        void validate_capacityZero_minViolation() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, 0,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);
            assertThat(violations).anySatisfy(v ->
                    assertThat(v.getPropertyPath().toString()).isEqualTo("capacity"));
        }

        @Test
        @DisplayName("capacity = 501 — @Max 위반")
        void validate_capacity501_maxViolation() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, 501,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);
            assertThat(violations).anySatisfy(v ->
                    assertThat(v.getPropertyPath().toString()).isEqualTo("capacity"));
        }

        @Test
        @DisplayName("locationLat = 91.0 — @DecimalMax 위반")
        void validate_latOutOfRange_decimalMaxViolation() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, 91.0, null, null,
                    OffsetDateTime.now().plusDays(1),
                    null
            );

            final Set<ConstraintViolation<CreateRaidRequest>> violations = validator.validate(req);
            assertThat(violations).anySatisfy(v ->
                    assertThat(v.getPropertyPath().toString()).isEqualTo("locationLat"));
        }

        @Test
        @DisplayName("isScheduleWindowValid — endAt 이 scheduledAt 보다 이전이면 false")
        void isScheduleWindowValid_endBeforeScheduled_returnsFalse() {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(2),
                    OffsetDateTime.now().plusDays(1)
            );

            assertThat(req.isScheduleWindowValid()).isFalse();
        }
    }
}
