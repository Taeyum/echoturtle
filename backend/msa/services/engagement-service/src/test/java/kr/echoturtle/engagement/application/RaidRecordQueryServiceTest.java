package kr.echoturtle.engagement.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * RaidRecordQueryService 단위 테스트.
 *
 * <p>RAID_ONLY 가시성 필터링 케이스를 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RaidRecordQueryService 단위 테스트")
class RaidRecordQueryServiceTest {

    @Mock
    RaidRepository raidRepository;

    @Mock
    EngagementParticipationRepository participationRepository;

    @InjectMocks
    RaidRecordQueryService queryService;

    private static final UUID RAID_ID = UUID.randomUUID();
    private static final UUID HOST_ID = UUID.randomUUID();

    private Raid completedOfficialRaid() {
        final Raid raid = Raid.builder()
                .id(RAID_ID)
                .raidType(RaidType.OFFICIAL)
                .creatorId(HOST_ID)
                .status(RaidStatus.COMPLETED)
                .title("공식 레이드")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().minusHours(3))
                .endAt(OffsetDateTime.now().minusHours(1))
                .build();
        return raid;
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: RAID_ONLY 가시성 판단")
    class HappyPath {

        @Test
        @DisplayName("canReadRaidOnly — HOST 는 RAID_ONLY 항목을 포함할 수 있다")
        void canReadRaidOnly_host_returnsTrue() {
            // given
            final Raid raid = completedOfficialRaid();

            // when & then
            assertThat(queryService.canReadRaidOnly(raid, HOST_ID, "USER")).isTrue();
        }

        @Test
        @DisplayName("canReadRaidOnly — ADMIN 역할은 RAID_ONLY 항목을 포함할 수 있다")
        void canReadRaidOnly_admin_returnsTrue() {
            // given
            final Raid raid = completedOfficialRaid();

            // when & then
            assertThat(queryService.canReadRaidOnly(raid, UUID.randomUUID(), "ADMIN")).isTrue();
        }

        @Test
        @DisplayName("canReadRaidOnly — SUPER_ADMIN 역할은 RAID_ONLY 항목을 포함할 수 있다")
        void canReadRaidOnly_superAdmin_returnsTrue() {
            // given
            final Raid raid = completedOfficialRaid();

            // when & then
            assertThat(queryService.canReadRaidOnly(raid, UUID.randomUUID(), "SUPER_ADMIN")).isTrue();
        }

        @Test
        @DisplayName("canReadRaidOnly — active participant 는 RAID_ONLY 항목을 포함할 수 있다")
        void canReadRaidOnly_activeParticipant_returnsTrue() {
            // given
            final Raid raid = completedOfficialRaid();
            final UUID participantId = UUID.randomUUID();
            final EngagementParticipation participation = EngagementParticipation.builder()
                    .id(UUID.randomUUID())
                    .raidId(RAID_ID)
                    .userId(participantId)
                    .actorStateAtCreation(ActorState.REGISTERED)
                    .build();
            // APPLIED 상태 (isActive = true)
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, participantId))
                    .thenReturn(Optional.of(participation));

            // when & then
            assertThat(queryService.canReadRaidOnly(raid, participantId, "USER")).isTrue();
        }

        @Test
        @DisplayName("findOfficialCompleted — COMPLETED OFFICIAL 레이드를 반환한다")
        void findOfficialCompleted_exists_returns() {
            // given
            final Raid raid = completedOfficialRaid();
            when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(raid));

            // when
            final Raid result = queryService.findOfficialCompleted(RAID_ID);

            // then
            assertThat(result.getRaidType()).isEqualTo(RaidType.OFFICIAL);
            assertThat(result.getStatus()).isEqualTo(RaidStatus.COMPLETED);
        }

        @Test
        @DisplayName("findCompletedByType — CITIZEN 완료 레이드 페이지를 반환한다")
        void findCompletedByType_citizenType_returnsPage() {
            // given
            final PageRequest pageable = PageRequest.of(0, 5, Sort.by("scheduledAt").descending());
            final Raid raid = completedOfficialRaid();
            final Page<Raid> expected = new PageImpl<>(List.of(raid), pageable, 1);
            when(raidRepository.findByRaidTypeAndStatus(RaidType.CITIZEN, RaidStatus.COMPLETED, pageable))
                    .thenReturn(expected);

            // when
            final Page<Raid> result = queryService.findCompletedByType(RaidType.CITIZEN, pageable);

            // then
            assertThat(result.getTotalElements()).isEqualTo(1);
            assertThat(result.getContent()).hasSize(1);
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 비참여자/취소 참여자 RAID_ONLY 제거")
    class EdgeCases {

        @Test
        @DisplayName("canReadRaidOnly — OUTSIDER (비참여 USER) 는 RAID_ONLY 항목을 포함할 수 없다")
        void canReadRaidOnly_outsider_returnsFalse() {
            // given
            final Raid raid = completedOfficialRaid();
            final UUID outsiderId = UUID.randomUUID();
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, outsiderId))
                    .thenReturn(Optional.empty());

            // when & then
            assertThat(queryService.canReadRaidOnly(raid, outsiderId, "USER")).isFalse();
        }

        @Test
        @DisplayName("canReadRaidOnly — 취소된 참여자는 RAID_ONLY 항목을 포함할 수 없다")
        void canReadRaidOnly_cancelledParticipant_returnsFalse() {
            // given
            final Raid raid = completedOfficialRaid();
            final UUID cancelledUserId = UUID.randomUUID();
            final EngagementParticipation cancelled = EngagementParticipation.builder()
                    .id(UUID.randomUUID())
                    .raidId(RAID_ID)
                    .userId(cancelledUserId)
                    .actorStateAtCreation(ActorState.REGISTERED)
                    .build();
            cancelled.cancel(OffsetDateTime.now()); // CANCELLED 상태
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, cancelledUserId))
                    .thenReturn(Optional.of(cancelled));

            // when & then
            assertThat(queryService.canReadRaidOnly(raid, cancelledUserId, "USER")).isFalse();
        }

        @Test
        @DisplayName("canReadRaidOnly — GuestPrincipal (requesterId = 비호스트) 는 false 를 반환한다")
        void canReadRaidOnly_guestPrincipal_returnsFalse() {
            // given
            final Raid raid = completedOfficialRaid();
            final UUID guestUserId = UUID.randomUUID();
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, guestUserId))
                    .thenReturn(Optional.empty());

            // when & then
            assertThat(queryService.canReadRaidOnly(raid, guestUserId, null)).isFalse();
        }

        @Test
        @DisplayName("canReadRaidOnly — anonymous (requesterId=null) 는 false 를 반환한다")
        void canReadRaidOnly_anonymous_returnsFalse() {
            // given
            final Raid raid = completedOfficialRaid();

            // when & then
            assertThat(queryService.canReadRaidOnly(raid, null, null)).isFalse();
        }

        @Test
        @DisplayName("findCompletedByType — 완료된 레이드가 없으면 빈 페이지를 반환한다")
        void findCompletedByType_noCompletedRaids_returnsEmptyPage() {
            // given
            final PageRequest pageable = PageRequest.of(0, 5, Sort.by("scheduledAt").descending());
            when(raidRepository.findByRaidTypeAndStatus(RaidType.OFFICIAL, RaidStatus.COMPLETED, pageable))
                    .thenReturn(Page.empty(pageable));

            // when
            final Page<Raid> result = queryService.findCompletedByType(RaidType.OFFICIAL, pageable);

            // then
            assertThat(result.getTotalElements()).isZero();
            assertThat(result.getContent()).isEmpty();
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 상황")
    class NegativeTests {

        @Test
        @DisplayName("findOfficialCompleted — ACTIVE 상태 레이드 조회 시 BusinessException(RAID_NOT_FOUND) 을 던진다")
        void findOfficialCompleted_notCompleted_throwsNotFound() {
            // given
            final Raid activeRaid = Raid.builder()
                    .id(RAID_ID)
                    .raidType(RaidType.OFFICIAL)
                    .title("진행 중")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now().minusHours(1))
                    .endAt(OffsetDateTime.now().plusHours(1))
                    .build();
            activeRaid.activate(OffsetDateTime.now().minusMinutes(30));
            when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(activeRaid));

            // when & then
            assertThatThrownBy(() -> queryService.findOfficialCompleted(RAID_ID))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND));
        }

        @Test
        @DisplayName("findOfficialCompleted — CITIZEN 레이드 조회 시 BusinessException(RAID_NOT_FOUND) 을 던진다")
        void findOfficialCompleted_citizenType_throwsNotFound() {
            // given
            final Raid citizenRaid = Raid.builder()
                    .id(RAID_ID)
                    .raidType(RaidType.CITIZEN)
                    .status(RaidStatus.COMPLETED)
                    .title("시민 레이드")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now().minusHours(3))
                    .endAt(OffsetDateTime.now().minusHours(1))
                    .build();
            when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(citizenRaid));

            // when & then
            assertThatThrownBy(() -> queryService.findOfficialCompleted(RAID_ID))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND));
        }

        @Test
        @DisplayName("validateOfficialCompleted — 존재하지 않는 레이드 ID 면 BusinessException 을 던진다")
        void validateOfficialCompleted_notFound_throwsException() {
            // given
            when(raidRepository.findById(RAID_ID)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> queryService.validateOfficialCompleted(RAID_ID))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND));
        }

        @Test
        @DisplayName("findCompletedByType — raidType null 이면 NullPointerException 을 던진다")
        void findCompletedByType_nullRaidType_throwsNpe() {
            // given
            final PageRequest pageable = PageRequest.of(0, 5);

            // when & then
            assertThatThrownBy(() -> queryService.findCompletedByType(null, pageable))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("findCompletedByType — pageable null 이면 NullPointerException 을 던진다")
        void findCompletedByType_nullPageable_throwsNpe() {
            // when & then
            assertThatThrownBy(() -> queryService.findCompletedByType(RaidType.CITIZEN, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
