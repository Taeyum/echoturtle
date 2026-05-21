package kr.echoturtle.home.infrastructure.robotdevice;

import java.util.List;
import java.util.UUID;

/**
 * robot-device-service 활성 로봇 위치 목록 조회 클라이언트 포트.
 *
 * <p>home-service 는 이 포트를 통해 robot-device-service
 * {@code GET /api/v1/robot-devices/active-positions} 를 동기 호출한다.</p>
 *
 * <p>장애(timeout/5xx/서킷 오픈) 시 구현체는 빈 목록을 반환하며,
 * 호출자는 별도 예외 처리 없이 로봇 없음으로 처리 가능하다.</p>
 *
 * @since 2026-05-18
 */
public interface ActivePositionsClient {

    /**
     * 현재 활성(COLLECTING) 상태인 로봇 위치 목록을 조회한다.
     *
     * <p>raidId 가 있으면 해당 레이드에 속한 로봇만, 없으면 전체 활성 로봇을 반환한다.</p>
     *
     * @param raidId 필터링할 레이드 UUID (없으면 전체 반환)
     * @return 활성 로봇 위치 목록 (장애 시 빈 목록)
     * @since 2026-05-18
     */
    List<ActivePositionItem> findActivePositions(UUID raidId);
}
