package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 홈 화면 레이드 목록 쿼리 서비스 — active/idle 레이드 목록을 제공한다.
 *
 * <p>활성 레이드 페이지 조회와 예정 레이드 상위 5건 조회를 담당하며,
 * home 화면 비회원 공개 조회에 최적화된 읽기 전용 서비스이다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeRaidQueryService {

    /**
     * idle 레이드 고정 조회 건수.
     */
    static final int IDLE_LIMIT = 5;

    private final RaidRepository raidRepository;
    private final Clock systemClock;

    /**
     * 만료되지 않은 활성 레이드 목록을 페이지 조회한다.
     *
     * <p>{@code startAt} 내림차순으로 정렬하여 가장 최근 시작된 레이드를 우선 반환한다.
     * {@code endAt IS NULL OR endAt > now} 필터로 만료 레이드를 DB 레벨에서 제거한다.</p>
     *
     * @param pageable 페이지 설정
     * @return 만료되지 않은 ACTIVE 레이드 페이지 (모든 유형 포함)
     * @since 2026-05-17
     */
    public Page<Raid> findActive(final Pageable pageable) {
        Objects.requireNonNull(pageable, "pageable must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        return this.raidRepository.findActiveHomeRaids(RaidStatus.ACTIVE, now, pageable);
    }

    /**
     * 예정 레이드를 상위 5건 조회한다.
     *
     * <p>SCHEDULED 상태의 레이드를 {@code scheduledAt} 오름차순으로 정렬하여
     * 가장 빠른 일정의 레이드를 먼저 반환한다. 최대 {@value #IDLE_LIMIT}건으로 고정된다.</p>
     *
     * @return SCHEDULED 상태 레이드 목록 (최대 5건, scheduledAt 오름차순)
     * @since 2026-05-17
     */
    public List<Raid> findIdle() {
        return this.raidRepository.findIdleHomeRaids(
                RaidStatus.SCHEDULED,
                PageRequest.of(0, IDLE_LIMIT));
    }
}
