package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityType;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * {@link ActivityLogService} 단위 테스트.
 *
 * <p>cursor pagination 알고리즘 (limit clamp, limit+1 fetch, hasNext, nextCursor) +
 * dedup_key 멱등성 처리 (DataIntegrityViolationException silent skip) 를 검증한다.</p>
 *
 * @since 2026-05-19
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ActivityLogService")
class ActivityLogServiceTest {

    @Mock
    private ActivityLogRepository activityLogRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    private ActivityLogService service;

    @BeforeEach
    void setUp() {
        this.service = new ActivityLogService(this.activityLogRepository, this.uuidV7Generator);
    }

    @Nested
    @DisplayName("getMyActivities — cursor pagination")
    class GetMyActivities {

        @Test
        @DisplayName("Happy: cursor null + 페이지 한도 미만 → hasNext=false / nextCursor=null")
        void firstPage_belowLimit_noNext() {
            final UUID userId = UUID.randomUUID();
            final List<ActivityLog> stored = stubLogs(3);
            given(ActivityLogServiceTest.this.activityLogRepository.findByUserIdOrderByIdDesc(eq(userId), any(Limit.class)))
                    .willReturn(stored);

            final ActivityLogService.Page page = ActivityLogServiceTest.this.service.getMyActivities(userId, null, 20);

            Assertions.assertThat(page.items()).hasSize(3);
            Assertions.assertThat(page.hasNext()).isFalse();
            Assertions.assertThat(page.nextCursor()).isNull();
        }

        @Test
        @DisplayName("Happy: cursor null + limit+1 보다 많이 → 마지막 1건 제거 / hasNext=true / nextCursor 설정")
        void firstPage_overflow_hasNextAndCursor() {
            final UUID userId = UUID.randomUUID();
            final List<ActivityLog> stored = stubLogs(21);
            given(ActivityLogServiceTest.this.activityLogRepository.findByUserIdOrderByIdDesc(eq(userId), any(Limit.class)))
                    .willReturn(stored);

            final ActivityLogService.Page page = ActivityLogServiceTest.this.service.getMyActivities(userId, null, 20);

            Assertions.assertThat(page.items()).hasSize(20);
            Assertions.assertThat(page.hasNext()).isTrue();
            Assertions.assertThat(page.nextCursor()).isEqualTo(stored.get(19).getId());
        }

        @Test
        @DisplayName("Edge: limit 0 → 1 로 보정")
        void limitClamp_zeroToOne() {
            final UUID userId = UUID.randomUUID();
            given(ActivityLogServiceTest.this.activityLogRepository.findByUserIdOrderByIdDesc(eq(userId), any(Limit.class)))
                    .willReturn(stubLogs(0));

            ActivityLogServiceTest.this.service.getMyActivities(userId, null, 0);

            final ArgumentCaptor<Limit> captor = ArgumentCaptor.forClass(Limit.class);
            verify(ActivityLogServiceTest.this.activityLogRepository).findByUserIdOrderByIdDesc(eq(userId), captor.capture());
            // limit clamp(0→1) + fetch limit+1 = 2
            Assertions.assertThat(captor.getValue().max()).isEqualTo(2);
        }

        @Test
        @DisplayName("Edge: limit 500 → 100 으로 보정")
        void limitClamp_overMaxToHundred() {
            final UUID userId = UUID.randomUUID();
            given(ActivityLogServiceTest.this.activityLogRepository.findByUserIdOrderByIdDesc(eq(userId), any(Limit.class)))
                    .willReturn(stubLogs(0));

            ActivityLogServiceTest.this.service.getMyActivities(userId, null, 500);

            final ArgumentCaptor<Limit> captor = ArgumentCaptor.forClass(Limit.class);
            verify(ActivityLogServiceTest.this.activityLogRepository).findByUserIdOrderByIdDesc(eq(userId), captor.capture());
            // limit clamp(500→100) + fetch limit+1 = 101
            Assertions.assertThat(captor.getValue().max()).isEqualTo(101);
        }

        @Test
        @DisplayName("Happy: cursor non-null 이면 IdLessThan 쿼리 호출")
        void subsequentPage_callsIdLessThanQuery() {
            final UUID userId = UUID.randomUUID();
            final UUID cursor = UUID.randomUUID();
            given(ActivityLogServiceTest.this.activityLogRepository
                    .findByUserIdAndIdLessThanOrderByIdDesc(eq(userId), eq(cursor), any(Limit.class)))
                    .willReturn(stubLogs(5));

            ActivityLogServiceTest.this.service.getMyActivities(userId, cursor, 20);

            verify(ActivityLogServiceTest.this.activityLogRepository)
                    .findByUserIdAndIdLessThanOrderByIdDesc(eq(userId), eq(cursor), any(Limit.class));
        }
    }

    @Nested
    @DisplayName("record — write 멱등성")
    class Record {

        @Test
        @DisplayName("Happy: 정상 저장 시 true 반환")
        void normalSave_returnsTrue() {
            final UUID userId = UUID.randomUUID();
            final UUID generatedId = UUID.randomUUID();
            given(ActivityLogServiceTest.this.uuidV7Generator.next()).willReturn(generatedId);

            final boolean result = ActivityLogServiceTest.this.service.record(
                    userId, ActivityType.PARTICIPATION_APPLIED,
                    UUID.randomUUID(), "참여 신청", "APPLY:R:U", 5,
                    OffsetDateTime.now());

            Assertions.assertThat(result).isTrue();
            final org.mockito.ArgumentCaptor<ActivityLog> captor =
                    org.mockito.ArgumentCaptor.forClass(ActivityLog.class);
            verify(ActivityLogServiceTest.this.activityLogRepository).saveAndFlush(captor.capture());
            Assertions.assertThat(captor.getValue().getEarnedPoints()).isEqualTo(5);
        }

        @Test
        @DisplayName("Edge: dedupKey 중복 → DataIntegrityViolation catch → false 반환 (silent skip)")
        void duplicateDedupKey_returnsFalseSilently() {
            given(ActivityLogServiceTest.this.uuidV7Generator.next()).willReturn(UUID.randomUUID());
            org.mockito.Mockito.doThrow(new DataIntegrityViolationException("dedup_key conflict"))
                    .when(ActivityLogServiceTest.this.activityLogRepository).saveAndFlush(any(ActivityLog.class));

            final boolean result = ActivityLogServiceTest.this.service.record(
                    UUID.randomUUID(), ActivityType.PARTICIPATION_APPLIED,
                    UUID.randomUUID(), "참여 재신청", "APPLY:R:U", 5,
                    OffsetDateTime.now());

            Assertions.assertThat(result).isFalse();
        }

        @Test
        @DisplayName("Negative: userId null → NullPointerException + DB 호출 없음")
        void nullUserId_throwsAndNoSave() {
            Assertions.assertThatThrownBy(() -> ActivityLogServiceTest.this.service.record(
                    null, ActivityType.PARTICIPATION_APPLIED,
                    UUID.randomUUID(), "desc", "key", 0, OffsetDateTime.now()))
                    .isInstanceOf(NullPointerException.class);
            verifyNoInteractions(ActivityLogServiceTest.this.activityLogRepository);
        }

        @Test
        @DisplayName("Happy: earnedPoints=20 으로 적재 시 ActivityLog 의 earned_points 가 20")
        void verifyReward_persistedAsEarnedPoints() {
            final UUID userId = UUID.randomUUID();
            given(ActivityLogServiceTest.this.uuidV7Generator.next()).willReturn(UUID.randomUUID());

            ActivityLogServiceTest.this.service.record(
                    userId, ActivityType.PARTICIPATION_VERIFIED,
                    UUID.randomUUID(), "QR 인증 완료", "VERIFY:R:U", 20,
                    OffsetDateTime.now());

            final org.mockito.ArgumentCaptor<ActivityLog> captor =
                    org.mockito.ArgumentCaptor.forClass(ActivityLog.class);
            verify(ActivityLogServiceTest.this.activityLogRepository).saveAndFlush(captor.capture());
            Assertions.assertThat(captor.getValue().getEarnedPoints()).isEqualTo(20);
        }
    }

    private static List<ActivityLog> stubLogs(final int count) {
        final List<ActivityLog> list = new ArrayList<>();
        IntStream.range(0, count).forEach(i -> list.add(ActivityLog.builder()
                .id(UUID.randomUUID())
                .userId(UUID.randomUUID())
                .activityType(ActivityType.PARTICIPATION_APPLIED)
                .occurredAt(OffsetDateTime.now())
                .build()));
        return list;
    }
}
