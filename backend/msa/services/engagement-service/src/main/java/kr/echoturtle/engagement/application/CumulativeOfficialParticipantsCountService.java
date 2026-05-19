package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 공식 레이드 누적 참여자 수 쿼리 서비스.
 *
 * <p>home-service 의 {@code cumulativeStats.officialParticipantCount} 필드를 위해
 * OFFICIAL 레이드에 APPLIED/VERIFIED/COMPLETED 상태로 참여한 누적 건수를 제공한다.</p>
 *
 * <p>monolithic-app 의 {@code HomeActiveService} 가 사용하는
 * {@code participationRepository.countByRaidTypeAndStatusIn(RaidType.OFFICIAL, ACTIVE_PARTICIPATION_STATUSES)}
 * 와 동일한 집계 로직을 MSA engagement-service 에서 제공한다.</p>
 *
 * @since 2026-05-19
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CumulativeOfficialParticipantsCountService {

    /**
     * 누적 집계 대상 참여 상태 목록.
     *
     * <p>CANCELLED 를 제외한 활성 상태(APPLIED, VERIFIED, COMPLETED) 를 집계하여
     * monolithic-app 의 집계 기준과 parity 를 유지한다.</p>
     */
    static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
            ParticipationStatus.APPLIED,
            ParticipationStatus.VERIFIED,
            ParticipationStatus.COMPLETED
    );

    private final EngagementParticipationRepository participationRepository;

    /**
     * OFFICIAL 레이드 누적 참여자 수를 집계한다.
     *
     * <p>APPLIED, VERIFIED, COMPLETED 상태의 참여를 모두 합산하여 반환한다.
     * CANCELLED 상태는 집계에서 제외된다.</p>
     *
     * @return OFFICIAL 레이드의 누적 활성 참여자 수
     * @since 2026-05-19
     */
    public long countOfficialParticipants() {
        return this.participationRepository.countByRaidTypeAndStatusIn(
                RaidType.OFFICIAL, ACTIVE_PARTICIPATION_STATUSES);
    }
}
