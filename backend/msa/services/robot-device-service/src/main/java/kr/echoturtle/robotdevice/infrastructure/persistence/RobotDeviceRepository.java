package kr.echoturtle.robotdevice.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.robotdevice.domain.RobotDevice;
import kr.echoturtle.robotdevice.domain.RobotDeviceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 로봇 디바이스 JPA 리포지토리.
 *
 * <p>Spring Data JPA가 런타임에 구현체를 자동 생성한다.</p>
 *
 * @since 2026-05-10
 */
public interface RobotDeviceRepository extends JpaRepository<RobotDevice, UUID> {

    /**
     * 특정 상태의 모든 로봇 디바이스를 조회한다.
     *
     * @param status 조회할 운영 상태
     * @return 해당 상태의 로봇 디바이스 목록 (없으면 빈 리스트)
     */
    List<RobotDevice> findByStatus(RobotDeviceStatus status);

    /**
     * 특정 레이드에 속하고 지정 상태인 로봇 디바이스를 조회한다.
     *
     * @param currentRaidId 레이드 ID
     * @param status        조회할 운영 상태
     * @return 조건을 만족하는 로봇 디바이스 목록 (없으면 빈 리스트)
     */
    List<RobotDevice> findByCurrentRaidIdAndStatus(UUID currentRaidId, RobotDeviceStatus status);

    /**
     * 하드웨어 시리얼 번호로 로봇 디바이스를 조회한다.
     *
     * <p>MQTT 흐름의 {@code device_id}를 robot_device 도메인의 {@code serial_number}와 매칭한다.</p>
     *
     * @param serialNumber 제조사 부여 고유 시리얼 번호
     * @return 매칭 로봇 디바이스 (없으면 빈 Optional)
     */
    Optional<RobotDevice> findBySerialNumber(String serialNumber);

    /**
     * 로봇 코드로 로봇 디바이스를 조회한다.
     *
     * @param robotCode 로봇 식별 코드 (예: TURTLE-001)
     * @return 매칭 로봇 디바이스 (없으면 빈 Optional)
     */
    Optional<RobotDevice> findByRobotCode(String robotCode);

    /**
     * 로봇 코드 존재 여부를 확인한다.
     *
     * @param robotCode 로봇 식별 코드
     * @return 존재하면 {@code true}
     */
    boolean existsByRobotCode(String robotCode);

    /**
     * 시리얼 번호 존재 여부를 확인한다.
     *
     * @param serialNumber 하드웨어 시리얼 번호
     * @return 존재하면 {@code true}
     */
    boolean existsBySerialNumber(String serialNumber);
}
