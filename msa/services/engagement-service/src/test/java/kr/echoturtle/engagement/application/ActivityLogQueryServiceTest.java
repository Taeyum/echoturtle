package kr.echoturtle.engagement.application;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import kr.echoturtle.engagement.api.dto.ActivityLogResponse;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityLogType;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ActivityLogQueryService 단위 테스트.
 *
 * <p>Happy 5 / Edge 5 / Negative 5 = 15 케이스 구성.</p>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ActivityLogQueryService 단위 테스트")
class ActivityLogQueryServiceTest {

    @Mock
    private ActivityLogRepository activityLogRepository;

    @InjectMocks
    private ActivityLogQueryService service;

    private UUID userId;

    @BeforeEach
    void setUp() {
        this.userId = UUID.randomUUID();
    }

    private static ActivityLog stubLog(final UUID id) {
        return ActivityLog.builder()
                .id(id)
                .userId(UUID.randomUUID())
                .type(ActivityLogType.RAID_JOINED)
                .payload(JsonNodeFactory.instance.objectNode())
                .createdAt(Instant.now())
                .build();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("cursor null + 결과 size 미만 → nextCursor null 반환")
        void nullCursor_resultLessThanSize_nextCursorNull() {
            final List<ActivityLog> logs = List.of(stubLog(UUID.randomUUID()));
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(21)))
                    .thenReturn(logs);

            final ActivityLogResponse.Cursor result = service.findByUserId(userId, null, 20);

            assertThat(result.items()).hasSize(1);
            assertThat(result.nextCursor()).isNull();
        }

        @Test
        @DisplayName("결과가 size + 1 이면 마지막 항목의 id 가 nextCursor")
        void resultEqualsSizePlusOne_nextCursorIsLastItemId() {
            final List<ActivityLog> logs = buildLogs(6);
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(6)))
                    .thenReturn(logs);

            final ActivityLogResponse.Cursor result = service.findByUserId(userId, null, 5);

            assertThat(result.items()).hasSize(5);
            assertThat(result.nextCursor()).isEqualTo(logs.get(4).getId());
        }

        @Test
        @DisplayName("cursor 존재 시 repository 에 cursor 가 그대로 전달된다")
        void withCursor_passedToRepository() {
            final UUID cursor = UUID.randomUUID();
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), eq(cursor), eq(11)))
                    .thenReturn(Collections.emptyList());

            service.findByUserId(userId, cursor, 10);

            verify(activityLogRepository).findByUserIdWithCursor(eq(userId), eq(cursor), eq(11));
        }

        @Test
        @DisplayName("빈 결과 → 빈 items + null nextCursor")
        void emptyResult_emptyItemsAndNullNextCursor() {
            when(activityLogRepository.findByUserIdWithCursor(any(), isNull(), any()))
                    .thenReturn(Collections.emptyList());

            final ActivityLogResponse.Cursor result = service.findByUserId(userId, null, 10);

            assertThat(result.items()).isEmpty();
            assertThat(result.nextCursor()).isNull();
        }

        @Test
        @DisplayName("size=1 정확히 1건 반환 → nextCursor null")
        void sizeOne_exactlyOneResult_nextCursorNull() {
            final ActivityLog log = stubLog(UUID.randomUUID());
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(2)))
                    .thenReturn(List.of(log));

            final ActivityLogResponse.Cursor result = service.findByUserId(userId, null, 1);

            assertThat(result.items()).hasSize(1);
            assertThat(result.nextCursor()).isNull();
        }
    }

    // ─── Edge Case ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("size=0 입력 → effectiveSize=1 로 보정")
        void sizeZero_correctedToOne() {
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(2)))
                    .thenReturn(Collections.emptyList());

            service.findByUserId(userId, null, 0);

            verify(activityLogRepository).findByUserIdWithCursor(userId, null, 2);
        }

        @Test
        @DisplayName("size=100 입력 → effectiveSize=100 유지")
        void sizeHundred_maintainedAsHundred() {
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(101)))
                    .thenReturn(Collections.emptyList());

            service.findByUserId(userId, null, 100);

            verify(activityLogRepository).findByUserIdWithCursor(userId, null, 101);
        }

        @Test
        @DisplayName("size=200 입력 → effectiveSize=100 으로 capping")
        void sizeOverMax_cappedToHundred() {
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(101)))
                    .thenReturn(Collections.emptyList());

            service.findByUserId(userId, null, 200);

            verify(activityLogRepository).findByUserIdWithCursor(userId, null, 101);
        }

        @Test
        @DisplayName("size+1 정확히 반환 → items 에서 마지막 제외하고 nextCursor 설정")
        void exactlySizePlusOneReturned_lastItemBecomesCursor() {
            final List<ActivityLog> logs = buildLogs(3); // size=2, fetch=3
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(3)))
                    .thenReturn(logs);

            final ActivityLogResponse.Cursor result = service.findByUserId(userId, null, 2);

            assertThat(result.items()).hasSize(2);
            assertThat(result.nextCursor()).isEqualTo(logs.get(1).getId());
        }

        @Test
        @DisplayName("음수 size 입력 → effectiveSize=1 로 보정")
        void negativeSize_correctedToOne() {
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(2)))
                    .thenReturn(Collections.emptyList());

            service.findByUserId(userId, null, -5);

            verify(activityLogRepository).findByUserIdWithCursor(userId, null, 2);
        }
    }

    // ─── Negative Case ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 실패 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("userId null → NullPointerException")
        void nullUserId_throwsNpe() {
            assertThatThrownBy(() -> service.findByUserId(null, null, 10))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("userId must not be null");
        }

        @Test
        @DisplayName("repository 예외 → 그대로 전파")
        void repositoryThrows_propagated() {
            when(activityLogRepository.findByUserIdWithCursor(any(), any(), any()))
                    .thenThrow(new RuntimeException("DB error"));

            assertThatThrownBy(() -> service.findByUserId(userId, null, 10))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessage("DB error");
        }

        @Test
        @DisplayName("응답 items 이 null 을 포함하지 않는다")
        void resultItems_containsNoNulls() {
            final List<ActivityLog> logs = List.of(stubLog(UUID.randomUUID()));
            when(activityLogRepository.findByUserIdWithCursor(any(), any(), any()))
                    .thenReturn(logs);

            final ActivityLogResponse.Cursor result = service.findByUserId(userId, null, 10);

            assertThat(result.items()).doesNotContainNull();
        }

        @Test
        @DisplayName("size=1 + 결과 2건 → items 1건 + nextCursor 설정")
        void sizeOneWithTwoResults_firstItemReturnedWithCursor() {
            final List<ActivityLog> logs = buildLogs(2);
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(2)))
                    .thenReturn(logs);

            final ActivityLogResponse.Cursor result = service.findByUserId(userId, null, 1);

            assertThat(result.items()).hasSize(1);
            assertThat(result.nextCursor()).isEqualTo(logs.get(0).getId());
        }

        @Test
        @DisplayName("nextCursor 는 items 목록의 마지막 id 와 같다")
        void nextCursor_equalsLastItemId() {
            final List<ActivityLog> logs = buildLogs(11);
            when(activityLogRepository.findByUserIdWithCursor(eq(userId), isNull(), eq(11)))
                    .thenReturn(logs);

            final ActivityLogResponse.Cursor result = service.findByUserId(userId, null, 10);

            assertThat(result.nextCursor())
                    .isEqualTo(result.items().get(result.items().size() - 1).id());
        }
    }

    // ─── helpers ──────────────────────────────────────────────────────────────

    private static List<ActivityLog> buildLogs(final int count) {
        return java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> stubLog(UUID.randomUUID()))
                .toList();
    }
}
