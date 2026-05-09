package kr.echoturtle.common.event;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

/**
 * {@link OutboxPublishedMarker} 단위 테스트.
 *
 * <p>conditional update 결과(update count 0/1)에 따른 동작과
 * Clock 주입을 통한 publishedAt 시각 고정 검증을 수행한다.</p>
 *
 * @since 2026-05-10
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxPublishedMarker 단위 테스트")
class OutboxPublishedMarkerTest {

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private Clock clock;

    @InjectMocks
    private OutboxPublishedMarker marker;

    private static final Long OUTBOX_ID = 1L;
    private static final Instant FIXED_INSTANT = Instant.parse("2026-05-10T10:00:00Z");

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneOffset.UTC);
        given(clock.instant()).willReturn(FIXED_INSTANT);
    }

    // =========================================================
    // Happy Path (40%)
    // =========================================================

    @Nested
    @DisplayName("Happy Path — 정상 처리")
    class HappyPath {

        @Test
        @DisplayName("미발행 id 는 update count 1 — markPublishedIfUnpublished 가 호출된다")
        void markAsPublished_unpublishedId_updateCountOne() {
            // Given
            OffsetDateTime expectedAt = OffsetDateTime.ofInstant(FIXED_INSTANT, ZoneOffset.UTC);
            given(outboxRepository.markPublishedIfUnpublished(eq(OUTBOX_ID), any()))
                    .willReturn(1);

            // When
            marker.markAsPublished(OUTBOX_ID);

            // Then
            verify(outboxRepository).markPublishedIfUnpublished(OUTBOX_ID, expectedAt);
        }

        @Test
        @DisplayName("Clock 주입으로 publishedAt 시각이 고정된다")
        void markAsPublished_usesInjectedClock() {
            // Given
            OffsetDateTime fixedTime = OffsetDateTime.ofInstant(FIXED_INSTANT, ZoneOffset.UTC);
            given(outboxRepository.markPublishedIfUnpublished(OUTBOX_ID, fixedTime)).willReturn(1);

            // When
            marker.markAsPublished(OUTBOX_ID);

            // Then — Clock 으로 결정된 fixedTime 이 repository 에 전달되었는지 검증
            verify(outboxRepository).markPublishedIfUnpublished(OUTBOX_ID, fixedTime);
        }
    }

    // =========================================================
    // Edge Case (30%)
    // =========================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("이미 published id 는 update count 0 — 예외 없이 no-op 처리된다")
        void markAsPublished_alreadyPublished_noOpNoException() {
            // Given
            given(outboxRepository.markPublishedIfUnpublished(eq(OUTBOX_ID), any()))
                    .willReturn(0);

            // When / Then — 예외 없이 정상 종료
            marker.markAsPublished(OUTBOX_ID);
            verify(outboxRepository).markPublishedIfUnpublished(eq(OUTBOX_ID), any());
        }

        @Test
        @DisplayName("존재하지 않는 id 는 update count 0 — 예외 없이 no-op 처리된다")
        void markAsPublished_nonExistentId_noOpNoException() {
            // Given
            Long nonExistentId = 999L;
            given(outboxRepository.markPublishedIfUnpublished(eq(nonExistentId), any()))
                    .willReturn(0);

            // When / Then — 예외 없이 정상 종료
            marker.markAsPublished(nonExistentId);
            verify(outboxRepository).markPublishedIfUnpublished(eq(nonExistentId), any());
        }
    }

    // =========================================================
    // Negative Test (30%)
    // =========================================================

    @Nested
    @DisplayName("Negative Test — 비정상 조건")
    class NegativeTest {

        @Test
        @DisplayName("repository 예외는 호출자로 전파된다")
        void markAsPublished_repositoryThrows_propagatesException() {
            // Given
            given(outboxRepository.markPublishedIfUnpublished(eq(OUTBOX_ID), any()))
                    .willThrow(new org.springframework.dao.DataIntegrityViolationException("db error"));

            // When / Then
            org.junit.jupiter.api.Assertions.assertThrows(
                    org.springframework.dao.DataAccessException.class,
                    () -> marker.markAsPublished(OUTBOX_ID));
        }
    }
}
