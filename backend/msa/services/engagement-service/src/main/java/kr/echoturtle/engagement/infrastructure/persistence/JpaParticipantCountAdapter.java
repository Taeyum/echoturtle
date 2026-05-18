package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.application.port.ParticipantCountPort;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * {@link ParticipantCountPort} 의 JPA 기반 구현체.
 *
 * <p>{@link EngagementParticipationRepository#countGroupByRaidId} 를 위임하여
 * 레이드별 참여자 수를 집계한다.</p>
 *
 * @since 2026-05-17
 */
@Component
@RequiredArgsConstructor
public class JpaParticipantCountAdapter implements ParticipantCountPort {

    private final EngagementParticipationRepository participationRepository;

    /**
     * {@inheritDoc}
     */
    @Override
    public Map<UUID, Long> countByRaidIds(
            final List<UUID> raidIds,
            final List<ParticipationStatus> statuses) {
        if (raidIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = this.participationRepository.countGroupByRaidId(raidIds, statuses);
        return rows.stream()
                .collect(Collectors.toMap(
                        row -> (UUID) row[0],
                        row -> ((Number) row[1]).longValue()
                ));
    }
}
