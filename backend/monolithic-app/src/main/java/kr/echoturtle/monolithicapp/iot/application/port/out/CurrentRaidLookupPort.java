package kr.echoturtle.monolithicapp.iot.application.port.out;

import java.util.Optional;
import java.util.UUID;

/**
 * IoT 디바이스 식별자로부터 현재 attach 된 raid 식별자를 조회하는 Port.
 *
 * <p>IoT 도메인이 robotdevice 도메인의 영속성에 직접 의존하지 않도록 인터페이스로 격리한다.
 * MQTT trash detection 수신 시점에 본 Port 로 현재 raid 컨텍스트를 lookup 하여 detection 에 attach 한다.
 *
 * @since 2026-05-08
 */
public interface CurrentRaidLookupPort {

    /**
     * IoT 디바이스 식별자에 대응하는 robot 의 현재 raid 식별자를 조회한다.
     *
     * <p>매칭 robot 이 없거나 robot 이 raid 에 attach 되지 않은 경우 {@link Optional#empty()} 를 반환한다.
     *
     * @param deviceId IoT MQTT 메시지의 디바이스 식별자
     * @return 매칭 raid 식별자. 매칭되지 않으면 빈 Optional
     * @since 2026-05-08
     */
    Optional<UUID> findCurrentRaidIdByDeviceId(String deviceId);
}
