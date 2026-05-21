package kr.echoturtle.robotdevice.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotdevice.application.dto.RobotDeviceResponse;
import kr.echoturtle.robotdevice.domain.RobotDeviceErrorCode;
import kr.echoturtle.robotdevice.domain.RobotDeviceStatus;
import kr.echoturtle.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로봇 디바이스 조회 전용 서비스.
 *
 * <p>읽기 전용 트랜잭션을 클래스 레벨로 선언하여 모든 메서드에 적용한다.</p>
 * <p>쓰기 작업은 {@link RobotDeviceCommandService} 에서 처리한다.</p>
 *
 * @since 2026-05-10
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RobotDeviceQueryService {

    private final RobotDeviceRepository robotDeviceRepository;

    /**
     * 전체 로봇 디바이스 목록을 조회한다.
     *
     * @return 전체 로봇 디바이스 응답 DTO 목록 (없으면 빈 리스트)
     */
    public List<RobotDeviceResponse> findAll() {
        return this.robotDeviceRepository.findAll()
                .stream()
                .map(RobotDeviceResponse::from)
                .toList();
    }

    /**
     * UUID로 특정 로봇 디바이스를 조회한다.
     *
     * @param deviceId 조회할 디바이스 UUID
     * @return 조회된 디바이스 응답 DTO
     * @throws BusinessException 디바이스를 찾을 수 없는 경우
     */
    public RobotDeviceResponse findById(final UUID deviceId) {
        return this.robotDeviceRepository.findById(deviceId)
                .map(RobotDeviceResponse::from)
                .orElseThrow(() -> new BusinessException(RobotDeviceErrorCode.DEVICE_NOT_FOUND));
    }

    /**
     * 활성({@code COLLECTING}) 상태인 로봇 디바이스의 위치 목록을 조회한다.
     *
     * <p>raidId가 제공되면 해당 레이드에 속한 활성 로봇만 반환하고,
     * raidId가 없으면 전체 COLLECTING 상태 로봇을 반환한다.</p>
     *
     * @param raidId 특정 레이드로 필터링할 레이드 ID (없으면 전체 조회)
     * @return 활성 로봇 디바이스 응답 DTO 목록 (없으면 빈 리스트)
     */
    public List<RobotDeviceResponse> findActivePositions(final Optional<UUID> raidId) {
        return raidId
                .map(id -> this.robotDeviceRepository.findByCurrentRaidIdAndStatus(id, RobotDeviceStatus.COLLECTING))
                .orElseGet(() -> this.robotDeviceRepository.findByStatus(RobotDeviceStatus.COLLECTING))
                .stream()
                .map(RobotDeviceResponse::from)
                .toList();
    }
}
