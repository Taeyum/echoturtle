package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 참여 조회 전용 ACL(Anti-Corruption Layer) 인터페이스.
 *
 * <p>외부 도메인(robotcollection 등)이 ParticipationRepository를 직접 참조하지 않도록
 * 격리한다. cross-domain 참여자 수 집계가 필요한 경우 이 인터페이스를 통해서만 접근한다.</p>
 *
 * <p>N+1 문제 방지를 위해 배치 조회 메서드({@link #countActiveByRaidIds})를 제공한다.
 * 단건 반복 조회 대신 복수 raidId를 한 번의 GROUP BY 쿼리로 처리한다.</p>
 *
 * @since 2026-04-23
 */
public interface ParticipationQueryService {

    /**
     * 복수 레이드의 활성 참여자 수를 배치 조회한다 — N+1 방지용 단일 쿼리.
     *
     * <p>결과 Map에 없는 raidId는 참여자가 0명임을 의미한다.
     * 호출측은 {@code counts.getOrDefault(raidId, 0L)}로 안전하게 조회한다.</p>
     *
     * <p>반환되는 Map은 수정 불가(unmodifiable)이다. 변경이 필요하면 복사 후 사용한다.</p>
     *
     * @param raidIds  집계할 레이드 ID 목록. 비어 있으면 빈 Map 반환
     * @param statuses 집계 대상 참여 상태 목록 (예: APPLIED, VERIFIED, COMPLETED)
     * @return raidId → 참여자 수 수정 불가(unmodifiable) Map. never {@code null}
     * @since 2026-04-23
     */
    Map<UUID, Long> countActiveByRaidIds(List<UUID> raidIds, List<ParticipationStatus> statuses);
}
