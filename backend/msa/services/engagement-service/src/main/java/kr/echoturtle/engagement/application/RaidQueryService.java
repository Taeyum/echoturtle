package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 레이드 read-only 쿼리 서비스 — home-service composite 조회용 downstream 엔드포인트를 제공한다.
 *
 * <p>활성 레이드 단건 조회 및 참여자 수 집계만 담당하며,
 * 상태 전이·이벤트 발행은 {@link RaidService} 에 위임한다.</p>
 *
 * @since 2026-05-16
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RaidQueryService {

    /**
     * home-service 의 {@code ACTIVE_PARTICIPATION_STATUSES} 와 동일한 집계 대상 상태 목록.
     */
    static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
            ParticipationStatus.APPLIED,
            ParticipationStatus.VERIFIED,
            ParticipationStatus.COMPLETED
    );

    private final RaidRepository raidRepository;
    private final EngagementParticipationRepository participationRepository;
    private final Clock systemClock;

    /**
     * 지정 유형의 활성 레이드 단건을 조회한다.
     *
     * <p>가장 최근에 시작된 {@link RaidStatus#ACTIVE} 레이드 중 {@code endAt IS NULL} 이거나
     * {@code endAt > now} 인 레이드를 DB 레벨에서 필터링하여 반환한다.
     * 스케줄러 지연 시에도 만료된 레이드가 노출되지 않는다.</p>
     *
     * @param raidType 레이드 유형 (예: {@link RaidType#OFFICIAL})
     * @return 만료되지 않은 활성 레이드 Optional — 없으면 비어있음
     * @since 2026-05-16
     */
    public Optional<Raid> findActiveRaid(final RaidType raidType) {
        Objects.requireNonNull(raidType, "raidType must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        return this.raidRepository
                .findVisibleActiveRaids(raidType, RaidStatus.ACTIVE, now, PageRequest.of(0, 1))
                .stream().findFirst();
    }

    /**
     * 레이드의 활성 참여자 수를 집계한다.
     *
     * <p>APPLIED + VERIFIED + COMPLETED 상태를 합산한다.
     * 레이드가 존재하지 않아도 {@code 0} 을 반환하며 예외를 발생시키지 않는다.</p>
     *
     * @param raidId 레이드 ID
     * @return 활성 참여자 수 (레이드 미존재 시 0)
     * @since 2026-05-16
     */
    public long countParticipants(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        return this.participationRepository.countByRaidIdAndStatusIn(raidId, ACTIVE_PARTICIPATION_STATUSES);
    }

    /**
     * 지정 유형의 만료되지 않은 활성 레이드 수를 집계한다.
     *
     * <p>{@code endAt IS NULL OR endAt > now} 필터를 포함하여 만료 레이드를 제외한다.
     * long 반환값을 int 로 좁힌다 — 실제 동시 활성 레이드 수는 소수이므로 overflow 는 발생하지 않는다.</p>
     *
     * @param raidType 레이드 유형 (예: {@link RaidType#OFFICIAL})
     * @return 만료되지 않은 활성 레이드 수
     * @since 2026-05-16
     */
    public int countActive(final RaidType raidType) {
        Objects.requireNonNull(raidType, "raidType must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        return (int) this.raidRepository.countVisibleActive(raidType, RaidStatus.ACTIVE, now);
    }
}
