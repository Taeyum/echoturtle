package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.RankingWeeklySnapshot;
import kr.echoturtle.monolithicapp.engagement.dto.WeeklyRankingResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RankingWeeklySnapshotRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/**
 * 주간 랭킹 조회 서비스.
 *
 * <p>주간 스냅샷은 cross-cutting 스케줄러(매주 월요일 KST 00:00)가 갱신한다.
 * 본 서비스는 스냅샷 데이터를 읽기 전용으로 조회한다.</p>
 *
 * <p>N+1 경고: {@code displayName}은 현재 참여자별 단건 조회({@code UserService.findById})로 처리한다.
 * 대용량 조회 시 {@code UserService.findByIdIn} 배치 조회로 최적화를 권장한다.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RankingService {

    private final RankingWeeklySnapshotRepository rankingRepository;
    private final UserService userService;

    /**
     * 주간 랭킹을 조회한다.
     *
     * <p>{@code weekStart}가 null이면 이번 주 월요일(KST 기준 {@link TemporalAdjusters#previousOrSame})을 자동 적용한다.
     * {@code size}는 호출자가 최대값(100)으로 제한한 후 전달해야 한다.</p>
     *
     * <p>후속 이슈 FU-002에서 UserService.findByIdIn 도입 후 배치 조회로 N+1 해소 예정.</p>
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

        List<WeeklyRankingResponse.Entry> entries = rows.stream()
                .map(snapshot -> {
                    String displayName = this.userService.findById(snapshot.getUserId()).displayName();
                    return new WeeklyRankingResponse.Entry(
                            snapshot.getUserId(),
                            displayName,
                            snapshot.getRank(),
                            snapshot.getPoints()
                    );
                })
                .toList();

        return new WeeklyRankingResponse(week, entries);
    }
}
