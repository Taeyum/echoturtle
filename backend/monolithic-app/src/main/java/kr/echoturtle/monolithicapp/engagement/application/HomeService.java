package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.application.port.UserNicknameLookupPort;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 홈 화면 활성/예정 레이드 카드 조회 서비스.
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeService {

    private static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
            ParticipationStatus.APPLIED,
            ParticipationStatus.VERIFIED,
            ParticipationStatus.COMPLETED
    );

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final UserNicknameLookupPort userNicknameLookupPort;
    private final Clock clock;

    /**
     * 현재 진행 중인 레이드 목록을 조회한다.
     *
     * <p>스케줄러가 단일 writer로 만료 상태 전이를 담당하므로 GET은 read-only로 동작한다.
     * 후속 이슈 FU-003에서 DB-level LIMIT 도입 예정 (현재는 ACTIVE 다수 시 전량 fetch)</p>
     *
     * @return ACTIVE 상태 레이드 응답 목록
     * @since 2026-04-23
     */
    @Deprecated(forRemoval = true, since = "2026-04-25")
    public List<RaidResponse> getActive() {
        final OffsetDateTime now = OffsetDateTime.now(this.clock);
        final List<Raid> activeRaids = this.raidRepository.findByStatusOrderByStartAtDesc(RaidStatus.ACTIVE)
                .stream()
                .filter(r -> !r.isExpiredAt(now))
                .toList();
        final Map<UUID, String> nicknames = resolveNicknames(activeRaids);
        return activeRaids.stream()
                .map(r -> RaidResponse.from(r, 0, nicknames.get(r.getCreatorId()), now))
                .toList();
    }

    /**
     * 예정된 레이드 목록을 최대 5건 조회한다 — 홈 화면 idle 카드용.
     *
     * <p>SCHEDULED 상태 레이드를 예정일 오름차순으로 반환하며, 결과는 최대 5건이고 never null이다.
     * DB 레벨 TOP 5 제한({@code findFirst5...})을 사용하여 불필요한 전체 로우 fetch를 방지한다.</p>
     *
     * @return SCHEDULED 상태 레이드 응답 목록 (최대 5건, never null)
     * @since 2026-04-23
     */
    public List<RaidResponse> getIdle() {
        final OffsetDateTime now = OffsetDateTime.now(this.clock);
        final List<Raid> raids =
                this.raidRepository.findFirst5VisibleByStatusInOrderByScheduledAtAsc(
                        List.of(RaidStatus.SCHEDULED),
                        now,
                        PageRequest.of(0, 5)
                );
        final Map<UUID, Long> participantCounts = this.countParticipants(raids);
        final Map<UUID, String> nicknames = this.resolveNicknames(raids);
        return raids.stream()
                .map(r -> RaidResponse.from(r, participantCounts.getOrDefault(r.getId(), 0L).intValue(), nicknames.get(r.getCreatorId()), now))
                .toList();
    }

    private Map<UUID, String> resolveNicknames(final List<Raid> raids) {
        if (raids.isEmpty()) return Map.of();
        final Collection<UUID> creatorIds = raids.stream()
                .map(Raid::getCreatorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return this.userNicknameLookupPort.findNicknamesByUserIds(creatorIds);
    }

    private Map<UUID, Long> countParticipants(final List<Raid> raids) {
        if (raids.isEmpty()) {
            return Map.of();
        }

        final List<UUID> raidIds = raids.stream()
                .map(Raid::getId)
                .toList();
        final List<Object[]> rows = this.participationRepository.countGroupByRaidId(
                raidIds,
                ACTIVE_PARTICIPATION_STATUSES
        );

        final Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            counts.put((UUID) row[0], (Long) row[1]);
        }
        return counts;
    }
}
