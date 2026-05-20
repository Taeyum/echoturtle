package kr.echoturtle.robotcollection.infrastructure.robotdevice;

import java.util.Optional;
import java.util.UUID;

/**
 * robot-device-service 로부터 기기의 현재 레이드 ID 를 조회하는 클라이언트 포트.
 *
 * <p>robot-collection-service 는 이 포트를 통해 robot-device-service
 * {@code GET /internal/devices/by-serial/{serial}/current-raid} 를 동기 호출한다.</p>
 *
 * <p>장애(timeout / 5xx / 서킷 오픈) 시 구현체는 {@link Optional#empty()} 를 반환하며 (fail-closed),
 * 호출자는 raidId null 로 판단하여 recorded 이벤트 발행을 skip 한다.</p>
 *
 * @since 2026-05-17
 */
public interface RobotDeviceCurrentRaidClient {

    /**
     * 기기 시리얼 번호로 현재 활성 레이드 ID 를 조회한다.
     *
     * <p>기기가 활성 레이드에 속하지 않거나 장애 시 {@link Optional#empty()} 를 반환한다.
     * 호출자는 empty 를 raidId=null 로 처리하여 recorded 이벤트 발행을 skip 해야 한다.</p>
     *
     * @param deviceSerial IoT 기기 시리얼 번호 (not null)
     * @return 현재 레이드 ID, 없거나 장애 시 empty
     * @since 2026-05-17
     */
    Optional<UUID> findCurrentRaidId(String deviceSerial);
}
