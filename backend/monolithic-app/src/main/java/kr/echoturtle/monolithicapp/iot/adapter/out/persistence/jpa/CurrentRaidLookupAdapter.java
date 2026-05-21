package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.monolithicapp.iot.application.port.out.CurrentRaidLookupPort;
import kr.echoturtle.monolithicapp.robotdevice.domain.RobotDevice;
import kr.echoturtle.monolithicapp.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * {@link CurrentRaidLookupPort} 의 robotdevice 기반 구현체.
 *
 * <p>IoT MQTT 메시지의 {@code device_id} (string) 를 {@link RobotDevice#getSerialNumber()} 와 매칭하여 매핑한다.
 * 매칭된 로봇의 {@code currentRaidId} 가 raid 컨텍스트가 된다 (robot 이 raid 에 attach 되지 않은 idle 순찰 시 null).
 *
 * @since 2026-05-08
 */
@Component
@RequiredArgsConstructor
public class CurrentRaidLookupAdapter implements CurrentRaidLookupPort {

    private final RobotDeviceRepository robotDeviceRepository;

    /**
     * 디바이스 식별자에 매칭되는 로봇의 현재 raid 식별자를 조회한다.
     *
     * @param deviceId IoT MQTT 디바이스 식별자
     * @return 매칭 raid 식별자. 매칭 robot 이 없거나 raid 미연결 시 빈 Optional
     * @since 2026-05-08
     */
    @Override
    public Optional<UUID> findCurrentRaidIdByDeviceId(final String deviceId) {
        if (deviceId == null) {
            return Optional.empty();
        }
        return this.robotDeviceRepository.findBySerialNumber(deviceId)
            .map(RobotDevice::getCurrentRaidId);
    }
}
