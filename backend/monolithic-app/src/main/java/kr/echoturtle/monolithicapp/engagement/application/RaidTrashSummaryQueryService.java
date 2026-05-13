package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.RaidTrashSummary;
import kr.echoturtle.monolithicapp.engagement.dto.RaidTrashSummaryResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidTrashSummaryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 레이드별 쓰레기 집계 조회 서비스.
 *
 * <p>레이드 ID에 해당하는 {@code raid_trash_summary} 행을 조회하여 응답 DTO로 변환한다.
 * 수거 기록이 없으면 빈 {@code items} 리스트를 반환한다.</p>
 *
 * @since 2026-05-13
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RaidTrashSummaryQueryService {

    private final RaidTrashSummaryRepository raidTrashSummaryRepository;

    /**
     * 레이드의 쓰레기 유형별 집계를 조회하여 응답 DTO로 반환한다.
     *
     * @param raidId 조회할 레이드 ID
     * @return 레이드별 쓰레기 집계 응답. 수거 기록이 없으면 빈 {@code items}
     * @since 2026-05-13
     */
    public RaidTrashSummaryResponse getByRaidId(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId는 null일 수 없습니다.");
        final List<RaidTrashSummary> rows = this.raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId);
        final List<RaidTrashSummaryResponse.Item> items = rows.stream()
                .map(row -> new RaidTrashSummaryResponse.Item(row.getTrashType().name(), row.getCount()))
                .toList();
        return new RaidTrashSummaryResponse(raidId, items);
    }
}
