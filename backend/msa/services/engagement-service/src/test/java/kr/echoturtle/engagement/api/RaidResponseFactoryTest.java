package kr.echoturtle.engagement.api;

import kr.echoturtle.engagement.api.dto.UnifiedRaidResponse;
import kr.echoturtle.engagement.application.port.ParticipantCountPort;
import kr.echoturtle.engagement.application.port.UserLookupPort;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserLookupResult;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserSummaryView;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RaidResponseFactory} 단위 테스트.
 *
 * <p>N+1 방지 배치 조합, fallback(user-service 다운), 빈 목록 처리를 검증한다.</p>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RaidResponseFactory 단위 테스트")
class RaidResponseFactoryTest {

    @Mock
    UserLookupPort userLookupPort;

    @Mock
    ParticipantCountPort participantCountPort;

    @InjectMocks
    RaidResponseFactory factory;

    private static final OffsetDateTime NOW = OffsetDateTime.now();

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("레이드 목록 N개 — user-service 1회 배치 조회로 닉네임 조합")
        void toUnifiedResponseList_multiplRaids_singleUserLookup() {
            UUID creatorId1 = UUID.randomUUID();
            UUID creatorId2 = UUID.randomUUID();
            Raid raid1 = buildRaid(creatorId1);
            Raid raid2 = buildRaid(creatorId2);
            List<Raid> raids = List.of(raid1, raid2);

            when(participantCountPort.countByRaidIds(anyList(), anyList()))
                    .thenReturn(Map.of(
                            raid1.getId(), 3L,
                            raid2.getId(), 5L
                    ));
            when(userLookupPort.findAllByIds(anyList()))
                    .thenReturn(new UserLookupResult.Ok(Map.of(
                            creatorId1, new UserSummaryView(creatorId1, "REGISTERED", "USER", "닉네임1"),
                            creatorId2, new UserSummaryView(creatorId2, "REGISTERED", "ADMIN", "닉네임2")
                    )));

            List<UnifiedRaidResponse> result = factory.toUnifiedResponseList(raids, NOW);

            assertThat(result).hasSize(2);
            assertThat(result.get(0).creatorNickname()).isEqualTo("닉네임1");
            assertThat(result.get(0).currentParticipants()).isEqualTo(3);
            assertThat(result.get(1).creatorNickname()).isEqualTo("닉네임2");
            assertThat(result.get(1).currentParticipants()).isEqualTo(5);

            // user-service는 단 1회 호출되어야 함 (N+1 방지 검증)
            verify(userLookupPort).findAllByIds(anyList());
        }

        @Test
        @DisplayName("단일 레이드 — 생성자 닉네임 포함 응답 반환")
        void toUnifiedResponse_singleRaid_includesNickname() {
            UUID creatorId = UUID.randomUUID();
            Raid raid = buildRaid(creatorId);
            when(userLookupPort.findAllByIds(List.of(creatorId)))
                    .thenReturn(new UserLookupResult.Ok(Map.of(
                            creatorId, new UserSummaryView(creatorId, "REGISTERED", "USER", "테스트닉네임")
                    )));

            UnifiedRaidResponse result = factory.toUnifiedResponse(raid, 7, NOW);

            assertThat(result.creatorNickname()).isEqualTo("테스트닉네임");
            assertThat(result.currentParticipants()).isEqualTo(7);
        }
    }

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("빈 레이드 목록 — 빈 결과 반환 (user-service 호출 없음)")
        void toUnifiedResponseList_emptyList_returnsEmpty() {
            List<UnifiedRaidResponse> result = factory.toUnifiedResponseList(List.of(), NOW);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("참여자 수 집계 결과 없는 레이드 — currentParticipants=0 으로 반환")
        void toUnifiedResponseList_noParticipants_returnsZeroCount() {
            UUID creatorId = UUID.randomUUID();
            Raid raid = buildRaid(creatorId);
            when(participantCountPort.countByRaidIds(anyList(), anyList()))
                    .thenReturn(Map.of());
            when(userLookupPort.findAllByIds(anyList()))
                    .thenReturn(new UserLookupResult.Ok(Map.of()));

            List<UnifiedRaidResponse> result = factory.toUnifiedResponseList(List.of(raid), NOW);

            assertThat(result.get(0).currentParticipants()).isEqualTo(0);
        }
    }

    @Nested
    @DisplayName("Negative: fallback 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("user-service 응답 불능 — creatorNickname=null 로 partial degradation 응답")
        void toUnifiedResponseList_upstreamDown_returnsNullNickname() {
            UUID creatorId = UUID.randomUUID();
            Raid raid = buildRaid(creatorId);
            when(participantCountPort.countByRaidIds(anyList(), anyList()))
                    .thenReturn(Map.of());
            when(userLookupPort.findAllByIds(anyList()))
                    .thenReturn(new UserLookupResult.UpstreamDown(new RuntimeException("timeout")));

            List<UnifiedRaidResponse> result = factory.toUnifiedResponseList(List.of(raid), NOW);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).creatorNickname()).isNull();
        }

        @Test
        @DisplayName("user-service가 해당 creatorId를 반환하지 않는 경우 — creatorNickname=null")
        void toUnifiedResponseList_missingCreatorInResponse_returnsNullNickname() {
            UUID creatorId = UUID.randomUUID();
            Raid raid = buildRaid(creatorId);
            when(participantCountPort.countByRaidIds(anyList(), anyList()))
                    .thenReturn(Map.of());
            when(userLookupPort.findAllByIds(anyList()))
                    .thenReturn(new UserLookupResult.Ok(Map.of())); // 요청 ID 없음

            List<UnifiedRaidResponse> result = factory.toUnifiedResponseList(List.of(raid), NOW);

            assertThat(result.get(0).creatorNickname()).isNull();
        }
    }

    private static Raid buildRaid(final UUID creatorId) {
        return Raid.builder()
                .id(UUID.randomUUID())
                .raidType(RaidType.CITIZEN)
                .creatorId(creatorId)
                .status(RaidStatus.SCHEDULED)
                .title("테스트 레이드")
                .capacity(30)
                .scheduledAt(NOW.plusDays(1))
                .endAt(NOW.plusDays(1).plusHours(3))
                .build();
    }
}
