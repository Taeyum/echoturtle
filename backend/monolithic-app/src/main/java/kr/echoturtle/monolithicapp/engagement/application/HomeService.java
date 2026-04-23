package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 홈 화면 활성/예정 레이드 카드 조회 서비스.
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeService {

    private static final int IDLE_LIMIT = 5;

    private final RaidRepository raidRepository;

    /**
     * 현재 진행 중인 레이드 목록을 조회한다.
     *
     * @return ACTIVE 상태 레이드 응답 목록
     * @since 2026-04-23
     */
    public List<RaidResponse> getActive() {
        return this.raidRepository.findByStatusOrderByStartAtDesc(RaidStatus.ACTIVE)
                .stream()
                .map(r -> RaidResponse.from(r, 0))
                .toList();
    }

    /**
     * 예정된 레이드 목록을 최대 5건 조회한다 — 홈 화면 idle 카드용.
     *
     * <p>SCHEDULED 상태 레이드를 예정일 오름차순으로 반환하며, 결과는 최대 5건이고 never null이다.</p>
     *
     * @return SCHEDULED 상태 레이드 응답 목록 (최대 5건, never null)
     * @since 2026-04-23
     */
    public List<RaidResponse> getIdle() {
        return this.raidRepository.findByStatusInOrderByScheduledAtAsc(List.of(RaidStatus.SCHEDULED))
                .stream()
                .limit(IDLE_LIMIT)
                .map(r -> RaidResponse.from(r, 0))
                .toList();
    }
}
