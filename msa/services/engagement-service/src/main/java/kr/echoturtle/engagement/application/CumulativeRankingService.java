package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.api.dto.CumulativeRankingResponse;
import kr.echoturtle.engagement.domain.CumulativeRankingSnapshot;
import kr.echoturtle.engagement.infrastructure.persistence.CumulativeRankingSnapshotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 누적 랭킹 서비스 — 최신 스냅샷 기반 상위 N 명 및 내 위치 조회를 담당한다.
 *
 * <p>스냅샷이 존재하지 않는 경우 빈 응답을 안전하게 반환한다 (fallback).
 * 내 위치는 스냅샷에 존재하지 않으면 null 로 반환한다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CumulativeRankingService {

    private static final int MAX_TOP = 100;

    private final CumulativeRankingSnapshotRepository rankingRepository;

    /**
     * 최신 스냅샷 기반 상위 N 명 랭킹과 내 위치를 조회한다.
     *
     * <p>스냅샷이 존재하지 않으면 빈 목록 + null me 를 반환한다.
     * userId 가 null 이면 me 는 항상 null 이다.</p>
     *
     * @param topN   상위 N 명 (1 이상 100 이하)
     * @param userId 내 위치 조회 대상 사용자 ID (null 이면 비인증 조회)
     * @return 누적 랭킹 응답
     * @since 2026-05-17
     */
    public CumulativeRankingResponse.Result top(final int topN, final UUID userId) {
        final Optional<Instant> latestSnapshotAt = this.rankingRepository.findLatestSnapshotAt();
        if (latestSnapshotAt.isEmpty()) {
            log.debug("누적 랭킹 스냅샷이 존재하지 않습니다. 빈 응답 반환");
            return new CumulativeRankingResponse.Result(Collections.emptyList(), null);
        }

        final Instant snapshotAt = latestSnapshotAt.get();
        final int effectiveTopN = Math.min(Math.max(topN, 1), MAX_TOP);

        final List<CumulativeRankingSnapshot> topSnapshots = this.rankingRepository
                .findBySnapshotAtOrderByRankAsc(snapshotAt, PageRequest.of(0, effectiveTopN));

        final List<CumulativeRankingResponse.RankingItem> topItems = topSnapshots.stream()
                .map(CumulativeRankingResponse.RankingItem::from)
                .toList();

        final CumulativeRankingResponse.RankingItem myItem = userId != null
                ? this.rankingRepository.findBySnapshotAtAndUserId(snapshotAt, userId)
                        .map(CumulativeRankingResponse.RankingItem::from)
                        .orElse(null)
                : null;

        return new CumulativeRankingResponse.Result(topItems, myItem);
    }
}
