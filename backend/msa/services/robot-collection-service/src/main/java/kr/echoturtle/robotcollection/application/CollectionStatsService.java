package kr.echoturtle.robotcollection.application;

import kr.echoturtle.robotcollection.api.dto.TodayStatsResponse;
import kr.echoturtle.robotcollection.api.dto.TodayStatsResponse.TodayStats;
import kr.echoturtle.robotcollection.api.dto.TodayStatsResponse.TrashTypeCount;
import kr.echoturtle.robotcollection.infrastructure.engagement.RaidActiveCountClient;
import kr.echoturtle.robotcollection.infrastructure.persistence.CollectionEventRepository;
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
 * 수거 통계 조회 애플리케이션 서비스.
 *
 * <p>오늘의 수거 통계({@link #today()})를 제공한다.
 * 기준 시각은 KST(Asia/Seoul) 자정 기준이며, {@link Clock}을 주입받아 테스트 시 시각을 고정할 수 있다.</p>
 *
 * <p>{@code activeRaids} 는 engagement-service {@code GET /api/v1/raids/active-count} cross-service 호출로 조회한다.
 * 장애 시 Resilience4j fallback 으로 {@code 0}을 반환하여 서비스 연속성을 유지한다.</p>
 *
 * @since 2026-05-16
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CollectionStatsService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final CollectionEventRepository collectionEventRepository;
    private final Clock clock;
    private final RaidActiveCountClient raidActiveCountClient;

    /**
     * KST 자정 기준 오늘의 수거 통계를 반환한다.
     *
     * <p>KST 자정({@code Asia/Seoul}) 기준 당일 집계를 수행한다.
     * {@code activeRaids} 는 engagement-service {@code /api/v1/raids/active-count} cross-service 호출로 조회한다.
     * 장애 시 Resilience4j fallback 으로 {@code 0}을 반환한다.</p>
     *
     * @return 오늘의 수거 통계 응답
     * @since 2026-05-16
     */
    public TodayStatsResponse today() {
        final LocalDate today = LocalDate.now(this.clock.withZone(KST));
        final OffsetDateTime from = today.atStartOfDay(KST).toOffsetDateTime();
        final OffsetDateTime to = today.plusDays(1).atStartOfDay(KST).toOffsetDateTime();

        final long totalCollected = this.collectionEventRepository.sumCountByCollectedAtBetween(from, to);
        final int activeRobots = this.collectionEventRepository.countDistinctRobotsBetween(from, to);
        final int activeRaids = this.raidActiveCountClient.countActive("OFFICIAL");
        final List<Object[]> agg = this.collectionEventRepository.aggregateByTrashTypeBetween(from, to);

        final String topTrashType = agg.isEmpty() ? null : (String) agg.get(0)[0];

        final List<TrashTypeCount> collectionByType;
        if (totalCollected == 0) {
            collectionByType = Collections.emptyList();
        } else {
            collectionByType = agg.stream()
                    .map(row -> {
                        final String type = (String) row[0];
                        final long count = ((Number) row[1]).longValue();
                        return TrashTypeCount.of(type, count, totalCollected);
                    })
                    .toList();
        }

        final TodayStats todayStats = new TodayStats(
                totalCollected,
                activeRobots,
                activeRaids,
                topTrashType,
                collectionByType
        );
        return new TodayStatsResponse(today, todayStats);
    }
}
