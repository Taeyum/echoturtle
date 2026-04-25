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

    private final RaidRepository raidRepository;

    /**
     * 현재 진행 중인 레이드 목록을 조회한다.
     *
     * <p>후속 이슈 FU-003에서 DB-level LIMIT 도입 예정 (현재는 Stream 미사용이지만 ACTIVE 다수 시 전량 fetch)</p>
     *
     * @return ACTIVE 상태 레이드 응답 목록
     * @since 2026-04-23
     */
    @Deprecated(forRemoval = true, since = "2026-04-25")
    public List<RaidResponse> getActive() {
        return this.raidRepository.findByStatusOrderByStartAtDesc(RaidStatus.ACTIVE)
                .stream()
                .map(r -> RaidResponse.from(r, 0))
                .toList();
    }

    /**
     * 예정된 레이드 목록을 최대 5건 조회한다 — 홈 화면 idle 카드용.
     *
     * <p>SCHEDULED 상태 레이드를 예정일 오름차순으로 반환하며, 결과는 최대 5건이고 never null이다.
     * DB 레벨 TOP 5 제한({@code findFirst5...})을 사용하여 불필요한 전체 로우 fetch를 방지한다.</p>
     *
     * @return SCHEDULED 상태 레이드 응답 목록 (최대 5건, never null)
     * @since 2026-04-23
     */
    public List<RaidResponse> getIdle() {
        return this.raidRepository.findFirst5ByStatusInOrderByScheduledAtAsc(List.of(RaidStatus.SCHEDULED))
                .stream()
                .map(r -> RaidResponse.from(r, 0))
                .toList();
    }
}
