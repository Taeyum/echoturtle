package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * {@link ParticipationQueryService} 구현체 — ParticipationRepository를 위임하여 read-only 집계를 제공한다.
 *
 * <p>외부 도메인이 engagement.infrastructure에 직접 의존하는 것을 방지하기 위해 ACL 패턴으로 도입하였다.
 * {@link #countActiveByRaidIds}는 단일 GROUP BY 쿼리로 N+1 문제를 방지한다.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParticipationQueryServiceImpl implements ParticipationQueryService {

    private final ParticipationRepository participationRepository;

    /**
     * 복수 레이드의 활성 참여자 수를 배치 조회하여 Map으로 변환한다.
     *
     * <p>raidIds가 비어 있으면 DB 조회 없이 즉시 빈 Map을 반환한다.</p>
     *
     * @param raidIds  집계할 레이드 ID 목록. 비어 있으면 빈 Map 반환
     * @param statuses 집계 대상 참여 상태 목록
     * @return raidId → 참여자 수 Map. never {@code null}
     * @since 2026-04-23
     */
    @Override
    public Map<UUID, Long> countActiveByRaidIds(
            final List<UUID> raidIds,
            final List<ParticipationStatus> statuses) {
        Objects.requireNonNull(raidIds, "raidIds는 필수입니다");
        Objects.requireNonNull(statuses, "statuses는 필수입니다");

        if (raidIds.isEmpty()) {
            return Collections.emptyMap();
        }

        final List<Object[]> rows = this.participationRepository.countGroupByRaidId(raidIds, statuses);
        final Map<UUID, Long> result = new HashMap<>(rows.size());
        for (final Object[] row : rows) {
            final UUID raidId = (UUID) row[0];
            final Long count = ((Number) row[1]).longValue();
            result.put(raidId, count);
        }
        return Collections.unmodifiableMap(result);
    }

}
