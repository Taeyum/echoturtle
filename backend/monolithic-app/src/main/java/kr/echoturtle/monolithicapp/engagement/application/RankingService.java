package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.RankingWeeklySnapshot;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import kr.echoturtle.monolithicapp.engagement.dto.WeeklyRankingResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RankingWeeklySnapshotRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.TurtleRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 주간 랭킹 조회 서비스.
 *
 * <p>주간 스냅샷은 cross-cutting 스케줄러(매주 월요일 KST 00:00)가 갱신한다.
 * 본 서비스는 스냅샷 데이터를 읽기 전용으로 조회한다.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class RankingService {

    private final RankingWeeklySnapshotRepository rankingRepository;
    private final TurtleRepository turtleRepository;
    private final UserService userService;

    /**
     * 주간 랭킹을 조회한다.
     *
     * <p>{@code weekStart}가 null이면 이번 주 월요일(KST 기준 {@link TemporalAdjusters#previousOrSame})을 자동 적용한다.
     * {@code size}는 호출자가 최대값(100)으로 제한한 후 전달해야 한다.</p>
     *
     * @param weekStart 주간 시작일 (월요일, null이면 이번 주 월요일)
     * @param size      조회할 상위 인원 수
     * @return 주간 랭킹 응답 DTO
     * @since 2026-04-23
     */
    public WeeklyRankingResponse getWeekly(final LocalDate weekStart, final int size) {
        LocalDate week = (weekStart != null)
                ? weekStart
                : LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        List<RankingWeeklySnapshot> rows = this.rankingRepository
                .findByWeekStartOrderByPointsDescRankAsc(week, PageRequest.of(0, size));
        final List<UUID> userIds = rows.stream()
                .map(RankingWeeklySnapshot::getUserId)
                .distinct()
                .toList();
        final Map<UUID, String> displayNamesByUserId = this.userService.findByIdIn(userIds)
                .entrySet()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().displayName()));

        List<WeeklyRankingResponse.Entry> entries = rows.stream()
                .map(snapshot -> new WeeklyRankingResponse.Entry(
                        snapshot.getUserId(),
                        displayNamesByUserId.get(snapshot.getUserId()),
                        snapshot.getRank(),
                        snapshot.getPoints()
                ))
                .toList();

        return new WeeklyRankingResponse(week, entries);
    }

    /**
     * 지정 기간의 주간 랭킹 스냅샷을 재산정하여 저장한다.
     *
     * <p>기존 동일 {@code weekStart} 스냅샷을 전량 삭제 후 재산정한다.
     * {@link TurtleRepository#findByOrderByTotalPointsDesc}로 상위 Turtle만 조회하여 순위를 부여한 뒤
     * {@link RankingWeeklySnapshotRepository#saveAll}로 일괄 저장한다.</p>
     *
     * <p>Turtle 데이터가 없는 경우 삭제만 수행하고 저장 없이 종료한다.</p>
     *
     * @param weekStart 주간 시작일 (월요일)
     * @param weekEnd   주간 종료일 (일요일)
     * @since 2026-04-24
     */
    @Transactional
    public void refreshWeeklySnapshot(final LocalDate weekStart, final LocalDate weekEnd) {
        log.info("주간 랭킹 스냅샷 재산정 시작 — weekStart={}, weekEnd={}", weekStart, weekEnd);

        int deleted = this.rankingRepository.deleteByWeekStart(weekStart);
        log.info("기존 스냅샷 삭제 완료 — weekStart={}, deletedCount={}", weekStart, deleted);

        List<Turtle> turtles = this.turtleRepository.findByOrderByTotalPointsDesc(PageRequest.of(0, 100));
        if (turtles.isEmpty()) {
            log.info("랭킹 대상 Turtle 없음 — 스냅샷 생성 생략");
            return;
        }

        List<RankingWeeklySnapshot> snapshots = new ArrayList<>(turtles.size());
        for (int i = 0; i < turtles.size(); i++) {
            Turtle turtle = turtles.get(i);
            snapshots.add(RankingWeeklySnapshot.builder()
                    .weekStart(weekStart)
                    .userId(turtle.getUserId())
                    .rank(i + 1)
                    .points(turtle.getTotalPoints())
                    .build());
        }

        this.rankingRepository.saveAll(snapshots);
        log.info("주간 랭킹 스냅샷 저장 완료 — weekStart={}, count={}", weekStart, snapshots.size());
    }
}
