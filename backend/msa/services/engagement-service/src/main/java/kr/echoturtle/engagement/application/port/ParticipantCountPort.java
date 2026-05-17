package kr.echoturtle.engagement.application.port;

import kr.echoturtle.engagement.domain.ParticipationStatus;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 레이드별 참여자 수 일괄 집계 Port.
 *
 * <p>레이드 ID 목록을 입력받아 각 레이드의 활성 참여자 수를 한 번의 DB 조회로 반환한다.
 * infrastructure 계층의 JPA Repository 구현에 의존하지 않도록 격리한다.</p>
 *
 * @since 2026-05-17
 */
public interface ParticipantCountPort {

    /**
     * 레이드 ID 목록과 대상 상태 목록으로 참여자 수를 일괄 집계한다.
     *
     * <p>결과 Map 에 없는 raidId 의 참여자 수는 0 으로 간주한다.</p>
     *
     * @param raidIds  집계할 레이드 ID 목록 (null 불가)
     * @param statuses 집계 대상 참여 상태 목록 (null 불가)
     * @return raidId → 참여자 수 맵 (결과 없는 ID 는 포함되지 않음)
     */
    Map<UUID, Long> countByRaidIds(List<UUID> raidIds, List<ParticipationStatus> statuses);
}
