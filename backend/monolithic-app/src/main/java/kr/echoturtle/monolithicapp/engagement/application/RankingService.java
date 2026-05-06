package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.CumulativeRankingSnapshot;
import kr.echoturtle.monolithicapp.engagement.domain.CumulativeRankingSnapshotId;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import kr.echoturtle.monolithicapp.engagement.dto.CumulativeRankingResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.CumulativeRankingSnapshotRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.TurtleRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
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
 * <p>누적 스냅샷은 cross-cutting 스케줄러(매일 KST 00:00)가 갱신한다.
 * 본 서비스는 스냅샷 데이터를 읽기 전용으로 조회한다.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class RankingService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final CumulativeRankingSnapshotRepository rankingRepository;
    private final TurtleRepository turtleRepository;
    private final UserService userService;

    /**
     * 누적 랭킹을 조회한다.
     *
     * <p>{@code snapshotDate}가 null이면 오늘(KST 기준)을 사용한다.
     * 요청 날짜의 스냅샷이 없으면 해당 날짜 이하에서 가장 최근 스냅샷을 조회한다.
     * {@code size}는 호출자가 최대값(100)으로 제한한 후 전달해야 한다.</p>
     *
     * @param snapshotDate 스냅샷 기준일 (null이면 오늘)
     * @param size      조회할 상위 인원 수
     * @param viewerId  현재 로그인 사용자 ID (없으면 null)
     * @return 누적 랭킹 응답 DTO
     * @since 2026-04-23
     */
    public CumulativeRankingResponse getCumulative(final LocalDate snapshotDate, final int size, final UUID viewerId) {
        final LocalDate requestedDate = (snapshotDate != null)
                ? snapshotDate
                : LocalDate.now(KST);
        final LocalDate resolvedSnapshotDate = this.rankingRepository
                .findFirstBySnapshotDateLessThanEqualOrderBySnapshotDateDesc(requestedDate)
                .map(CumulativeRankingSnapshot::getSnapshotDate)
                .orElse(requestedDate);

        List<CumulativeRankingSnapshot> rows = this.rankingRepository
                .findBySnapshotDateOrderByPointsDescRankAsc(resolvedSnapshotDate, PageRequest.of(0, size));
        final List<UUID> userIds = rows.stream()
                .map(CumulativeRankingSnapshot::getUserId)
                .distinct()
                .toList();
        final Map<UUID, UserResponse> usersById = this.userService.findByIdIn(userIds);

        List<CumulativeRankingResponse.Entry> entries = rows.stream()
                .map(snapshot -> new CumulativeRankingResponse.Entry(
                        snapshot.getUserId(),
                        usersById.get(snapshot.getUserId()) != null ? usersById.get(snapshot.getUserId()).nickname() : null,
                        usersById.get(snapshot.getUserId()) != null ? usersById.get(snapshot.getUserId()).profileImageUrl() : null,
                        snapshot.getRank(),
                        snapshot.getPoints()
                ))
                .toList();

        CumulativeRankingResponse.Entry myEntry = resolveMyEntry(resolvedSnapshotDate, viewerId, usersById);

        return new CumulativeRankingResponse(resolvedSnapshotDate, entries, myEntry);
    }

    private CumulativeRankingResponse.Entry resolveMyEntry(
            final LocalDate snapshotDate,
            final UUID viewerId,
            final Map<UUID, UserResponse> usersById) {
        if (viewerId == null) {
            return null;
        }

        return this.rankingRepository.findById(new CumulativeRankingSnapshotId(snapshotDate, viewerId))
                .map(snapshot -> {
                    final UserResponse user = usersById.computeIfAbsent(
                            snapshot.getUserId(),
                            this.userService::findById
                    );
                    return new CumulativeRankingResponse.Entry(
                            snapshot.getUserId(),
                            user.nickname(),
                            user.profileImageUrl(),
                            snapshot.getRank(),
                            snapshot.getPoints()
                    );
                })
                .orElse(null);
    }

    /**
     * 지정 기준일의 누적 랭킹 스냅샷을 재산정하여 저장한다.
     *
     * <p>기존 동일 {@code snapshotDate} 스냅샷을 전량 삭제 후 재산정한다.
     * {@link TurtleRepository#findByOrderByTotalPointsDesc}로 상위 Turtle만 조회하여 누적 포인트 기준 순위를 부여한 뒤
     * {@link CumulativeRankingSnapshotRepository#saveAll}로 일괄 저장한다.</p>
     *
     * <p>Turtle 데이터가 없는 경우 삭제만 수행하고 저장 없이 종료한다.</p>
     *
     * @param snapshotDate 스냅샷 기준일
     * @since 2026-04-24
     */
    @Transactional
    public void refreshDailyCumulativeSnapshot(final LocalDate snapshotDate) {
        log.info("누적 랭킹 스냅샷 재산정 시작 — snapshotDate={}", snapshotDate);

        int deleted = this.rankingRepository.deleteBySnapshotDate(snapshotDate);
        log.info("기존 스냅샷 삭제 완료 — snapshotDate={}, deletedCount={}", snapshotDate, deleted);

        List<Turtle> turtles = this.turtleRepository.findByOrderByTotalPointsDesc(PageRequest.of(0, 100));
        if (turtles.isEmpty()) {
            log.info("랭킹 대상 Turtle 없음 — 스냅샷 생성 생략");
            return;
        }

        List<CumulativeRankingSnapshot> snapshots = new ArrayList<>(turtles.size());
        for (int i = 0; i < turtles.size(); i++) {
            Turtle turtle = turtles.get(i);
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
}
