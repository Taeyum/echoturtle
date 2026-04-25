package kr.echoturtle.monolithicapp.robotcollection.application;

import kr.echoturtle.monolithicapp.engagement.application.RaidQueryService;
import kr.echoturtle.monolithicapp.robotcollection.dto.TodayStatsResponse;
import kr.echoturtle.monolithicapp.robotcollection.dto.TodayStatsResponse.TodayStats;
import kr.echoturtle.monolithicapp.robotcollection.dto.TodayStatsResponse.TrashTypeCount;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.CollectionEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;

/**
 * 오늘의 수거 통계 조회 서비스.
 *
 * <p>기준 시각은 KST(Asia/Seoul) 자정 기준이며, {@link Clock}을 주입받아 테스트 시 시각을 고정할 수 있다.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CollectionStatsService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final CollectionEventRepository repository;
    private final Clock clock;
    private final RaidQueryService raidQueryService;

    /**
     * KST 자정 기준 오늘의 수거 통계를 반환한다.
     *
     * @return 오늘 수거 통계 응답 DTO
     * @since 2026-04-23
     */
    public TodayStatsResponse today() {
        final LocalDate today = LocalDate.now(this.clock.withZone(KST));
        final OffsetDateTime from = today.atStartOfDay(KST).toOffsetDateTime();
        final OffsetDateTime to = today.plusDays(1).atStartOfDay(KST).toOffsetDateTime();

        final long totalCount = this.repository.sumCountByCollectedAtBetween(from, to);
        final int activeRobots = this.repository.countDistinctRobotsBetween(from, to);
        final int activeRaids = this.raidQueryService.countActiveRaids();
        final List<Object[]> agg = this.repository.aggregateByTrashTypeBetween(from, to);

        final String topTrashType = agg.isEmpty() ? null : (String) agg.get(0)[0];

        final List<TrashTypeCount> collectionByType;
        if (totalCount == 0) {
            collectionByType = Collections.emptyList();
        } else {
            collectionByType = agg.stream()
                    .map(row -> {
                        final String type = (String) row[0];
                        final long count = ((Number) row[1]).longValue();
                        return TrashTypeCount.of(type, count, totalCount);
                    })
                    .toList();
        }

        final TodayStats todayStats = new TodayStats(totalCount, activeRobots, activeRaids, topTrashType, collectionByType);
        return new TodayStatsResponse(today, todayStats);
    }
}
