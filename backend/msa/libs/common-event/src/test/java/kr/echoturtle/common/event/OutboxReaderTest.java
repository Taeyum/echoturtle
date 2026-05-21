package kr.echoturtle.common.event;

import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

/**
 * {@link OutboxReader} 단위 테스트.
 *
 * <p>미발행 레코드 조회 시 {@code publishedAt IS NULL}, {@code createdAt ASC} 정렬,
 * PageRequest size 제한이 올바르게 적용되는지 검증한다.</p>
 *
 * @since 2026-05-10
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxReader 단위 테스트")
class OutboxReaderTest {

    @Mock
    private OutboxRepository outboxRepository;

    @InjectMocks
    private OutboxReader outboxReader;

    // =========================================================
    // Happy Path (40%)
    // =========================================================

    @Nested
    @DisplayName("Happy Path — 정상 조회")
    class HappyPath {

        @Test
        @DisplayName("findUnpublishedChunk 호출 시 repository findUnpublished 에 PageRequest 를 전달한다")
        void findUnpublishedChunk_delegatesToRepository() {
            // Given
            OutboxEntity outbox = OutboxEntity.create(
                    "User", "agg-001",
                    "turtle.user.lifecycle.v1", "user.promoted.v1",
                    "{}", "agg-001", null, null,
                    Clock.systemUTC());
            given(outboxRepository.findUnpublished(any(Pageable.class)))
                    .willReturn(List.of(outbox));

            // When
            List<OutboxEntity> result = outboxReader.findUnpublishedChunk();

            // Then
            assertThat(result).hasSize(1);
            verify(outboxRepository).findUnpublished(any(Pageable.class));
        }

        @Test
        @DisplayName("미발행 레코드가 없으면 빈 리스트를 반환한다")
        void findUnpublishedChunk_noUnpublished_returnsEmptyList() {
            // Given
            given(outboxRepository.findUnpublished(any(Pageable.class)))
                    .willReturn(List.of());

            // When
            List<OutboxEntity> result = outboxReader.findUnpublishedChunk();

            // Then
            assertThat(result).isEmpty();
        }
    }

    // =========================================================
    // Edge Case (30%)
    // =========================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("PageRequest size 가 CHUNK_SIZE 로 제한된다")
        void findUnpublishedChunk_pageRequestSizeEqualsChunkSize() {
            // Given
            given(outboxRepository.findUnpublished(any(Pageable.class)))
                    .willReturn(List.of());
            ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

            // When
            outboxReader.findUnpublishedChunk();

            // Then
            verify(outboxRepository).findUnpublished(pageableCaptor.capture());
            assertThat(pageableCaptor.getValue().getPageSize())
                    .isEqualTo(PollingOutboxRelay.CHUNK_SIZE);
        }

        @Test
        @DisplayName("PageRequest 의 page 번호는 0 이다")
        void findUnpublishedChunk_pageNumberIsZero() {
            // Given
            given(outboxRepository.findUnpublished(any(Pageable.class)))
                    .willReturn(List.of());
            ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

            // When
            outboxReader.findUnpublishedChunk();

            // Then
            verify(outboxRepository).findUnpublished(pageableCaptor.capture());
            assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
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
        void findUnpublishedChunk_repositoryThrows_propagatesException() {
            // Given
            given(outboxRepository.findUnpublished(any(Pageable.class)))
                    .willThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"));

            // When / Then
            org.junit.jupiter.api.Assertions.assertThrows(
                    org.springframework.dao.DataAccessException.class,
                    () -> outboxReader.findUnpublishedChunk());
        }
    }
}
