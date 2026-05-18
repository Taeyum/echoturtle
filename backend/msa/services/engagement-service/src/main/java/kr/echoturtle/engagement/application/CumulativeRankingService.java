package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.application.dto.CumulativeRankingResponse;
import kr.echoturtle.engagement.application.port.UserLookupPort;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserLookupResult;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserSummaryView;
import kr.echoturtle.engagement.domain.CumulativeRankingSnapshot;
import kr.echoturtle.engagement.domain.CumulativeRankingSnapshotId;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.infrastructure.persistence.CumulativeRankingSnapshotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 누적 랭킹 조회 서비스.
 *
 * <p>누적 스냅샷은 {@link kr.echoturtle.engagement.application.scheduler.RankingSnapshotScheduler}
 * 가 매일 KST 00:00 에 갱신한다. 본 서비스는 스냅샷 데이터를 읽기 전용으로 조회한다.</p>
 *
 * <p>user-service 닉네임 조회는 {@link UserLookupPort} 배치 조회를 사용한다.
 * user-service 응답 불능 시 {@link UserLookupResult.UpstreamDown} 을 수신하여
 * nickname 필드를 null 로 대체(graceful degradation)한다.</p>
 *
 * @since 2026-05-18
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class CumulativeRankingService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final CumulativeRankingSnapshotRepository rankingRepository;
    private final TurtleStatsService turtleStatsService;
    private final UserLookupPort userLookupPort;

    /**
     * 누적 랭킹을 조회한다.
     *
     * <p>{@code snapshotDate}가 null이면 오늘(KST 기준)을 사용한다.
     * 요청 날짜의 스냅샷이 없으면 해당 날짜 이하에서 가장 최근 스냅샷을 조회한다.
     * {@code size}는 호출자가 최대값(100)으로 제한한 후 전달해야 한다.</p>
     *
     * @param snapshotDate 스냅샷 기준일 (null이면 오늘)
     * @param size         조회할 상위 인원 수
     * @param viewerId     현재 로그인 사용자 ID (없으면 null)
     * @return 누적 랭킹 응답 DTO
     * @since 2026-05-18
     */
    public CumulativeRankingResponse getCumulative(
            final LocalDate snapshotDate,
            final int size,
            final UUID viewerId) {
        final LocalDate requestedDate = (snapshotDate != null) ? snapshotDate : LocalDate.now(KST);
        final LocalDate resolvedDate = this.rankingRepository
                .findFirstBySnapshotDateLessThanEqualOrderBySnapshotDateDesc(requestedDate)
                .map(CumulativeRankingSnapshot::getSnapshotDate)
                .orElse(requestedDate);

        final List<CumulativeRankingSnapshot> rows = this.rankingRepository
                .findBySnapshotDateOrderByPointsDescRankAsc(resolvedDate, PageRequest.of(0, size));

        final List<UUID> userIds = rows.stream()
                .map(CumulativeRankingSnapshot::getUserId)
                .distinct()
                .toList();

        final Map<UUID, UserSummaryView> summaryMap = resolveUserSummaries(userIds);

        final List<CumulativeRankingResponse.Entry> entries = rows.stream()
                .map(snapshot -> buildEntry(snapshot, summaryMap))
                .toList();

        final CumulativeRankingResponse.Entry myEntry = resolveMyEntry(resolvedDate, viewerId, summaryMap);

        return new CumulativeRankingResponse(resolvedDate, entries, myEntry);
    }

    /**
     * 지정 기준일의 누적 랭킹 스냅샷을 재산정하여 저장한다.
     *
     * <p>기존 동일 {@code snapshotDate} 스냅샷을 전량 삭제 후 TurtleStats 상위 100명으로 재산정한다.
     * TurtleStats 데이터가 없는 경우 삭제만 수행하고 저장 없이 종료한다.</p>
     *
     * @param snapshotDate 스냅샷 기준일
     * @since 2026-05-18
     */
    @Transactional
    public void refreshDailyCumulativeSnapshot(final LocalDate snapshotDate) {
        log.info("누적 랭킹 스냅샷 재산정 시작 — snapshotDate={}", snapshotDate);

        final int deleted = this.rankingRepository.deleteBySnapshotDate(snapshotDate);
        log.info("기존 스냅샷 삭제 완료 — snapshotDate={}, deletedCount={}", snapshotDate, deleted);

        final List<TurtleStats> turtles = this.turtleStatsService.findTopByPoints(100);
        if (turtles.isEmpty()) {
            log.info("랭킹 대상 TurtleStats 없음 — 스냅샷 생성 생략");
            return;
        }

        final List<CumulativeRankingSnapshot> snapshots = new ArrayList<>(turtles.size());
        for (int i = 0; i < turtles.size(); i++) {
            final TurtleStats turtle = turtles.get(i);
            snapshots.add(CumulativeRankingSnapshot.builder()
                    .snapshotDate(snapshotDate)
                    .userId(turtle.getUserId())
                    .rank(i + 1)
                    .points(turtle.getTotalPoints())
                    .build());
        }

        this.rankingRepository.saveAll(snapshots);
        log.info("누적 랭킹 스냅샷 저장 완료 — snapshotDate={}, count={}", snapshotDate, snapshots.size());
    }

    private Map<UUID, UserSummaryView> resolveUserSummaries(final List<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        final UserLookupResult result = this.userLookupPort.findAllByIds(userIds);
        return switch (result) {
            case UserLookupResult.Ok ok -> ok.summaries();
            case UserLookupResult.UpstreamDown down -> {
                log.warn("user-service 조회 실패 — nickname null 대체, cause={}", down.cause().getMessage());
                yield Map.of();
            }
        };
    }

    private CumulativeRankingResponse.Entry buildEntry(
            final CumulativeRankingSnapshot snapshot,
            final Map<UUID, UserSummaryView> summaryMap) {
        final UserSummaryView view = summaryMap.get(snapshot.getUserId());
        return new CumulativeRankingResponse.Entry(
                snapshot.getUserId(),
                view != null ? view.nickname() : null,
                null,
                snapshot.getRank(),
                snapshot.getPoints()
        );
    }

    private CumulativeRankingResponse.Entry resolveMyEntry(
            final LocalDate snapshotDate,
            final UUID viewerId,
            final Map<UUID, UserSummaryView> summaryMap) {
        if (viewerId == null) {
            return null;
        }
        return this.rankingRepository
                .findById(new CumulativeRankingSnapshotId(snapshotDate, viewerId))
                .map(snapshot -> {
                    UserSummaryView view = summaryMap.get(snapshot.getUserId());
                    if (view == null) {
                        view = resolveSingleUser(snapshot.getUserId());
                    }
                    final String nickname = view != null ? view.nickname() : null;
                    return new CumulativeRankingResponse.Entry(
                            snapshot.getUserId(),
                            nickname,
                            null,
                            snapshot.getRank(),
                            snapshot.getPoints()
                    );
                })
                .orElse(null);
    }

    private UserSummaryView resolveSingleUser(final UUID userId) {
        final UserLookupResult result = this.userLookupPort.findAllByIds(List.of(userId));
        return switch (result) {
            case UserLookupResult.Ok ok -> ok.summaries().get(userId);
            case UserLookupResult.UpstreamDown ignored -> null;
        };
    }
}
