package kr.echoturtle.robotdevice.application;

import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotdevice.application.dto.RobotDeviceResponse;
import kr.echoturtle.robotdevice.domain.RobotDevice;
import kr.echoturtle.robotdevice.domain.RobotDeviceErrorCode;
import kr.echoturtle.robotdevice.domain.RobotDeviceStatus;
import kr.echoturtle.robotdevice.domain.RobotDeviceTelemetryPort;
import kr.echoturtle.robotdevice.domain.RobotDeviceTopics;
import kr.echoturtle.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * 로봇 디바이스 쓰기 작업(등록, 상태 갱신, 텔레메트리 갱신) 애플리케이션 서비스.
 *
 * <p>Outbox 패턴을 통해 Kafka 이벤트를 원자적으로 발행한다.
 * 모든 쓰기 메서드에서 트랜잭션 안에 OutboxPublisher 를 함께 호출하여
 * 이벤트 유실을 방지한다.</p>
 * <p>{@link RobotDeviceTelemetryPort}를 구현하여 infrastructure 계층의 Consumer 가
 * domain Port 를 통해 본 서비스를 호출한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RobotDeviceCommandService implements RobotDeviceTelemetryPort {

    private static final String SOURCE = "/turtle/robot-device-service";
    private static final String AGGREGATE_TYPE = "RobotDevice";

    private final RobotDeviceRepository robotDeviceRepository;
    private final UuidV7Generator uuidV7Generator;
    private final OutboxPublisher outboxPublisher;
    private final Clock clock;

    /**
     * 새 로봇 디바이스를 등록하고 outbound broadcast 이벤트를 발행한다.
     *
     * <p>robotCode 와 serialNumber 중복 검증을 선행한다.
     * outbound topic 은 {@link RobotDeviceTopics#ROBOT_DEVICE_STATE_V1} 을 사용하여
     * mqtt-bridge-service 가 발행하는 {@code turtle.robot.status.v1} (raw input) 과 분리한다.
     * 이로써 본 서비스의 {@code RobotDeviceEventConsumer} 가 자기 이벤트를 다시 소비하는
     * NO_SELF_CONSUME 위반을 구조적으로 차단한다.</p>
     *
     * @param robotCode    로봇 식별 코드 (TURTLE-NNN 형식)
     * @param serialNumber 하드웨어 시리얼 번호
     * @param name         로봇 표시명
     * @return 등록된 디바이스 응답 DTO
     * @throws BusinessException robotCode 또는 serialNumber 가 중복된 경우
     * @since 2026-05-10
     */
    @Transactional
    public RobotDeviceResponse register(final String robotCode, final String serialNumber, final String name) {
        Assert.hasText(robotCode, "robotCode는 필수입니다");
        Assert.hasText(serialNumber, "serialNumber는 필수입니다");
        Assert.hasText(name, "name은 필수입니다");

        if (this.robotDeviceRepository.existsByRobotCode(robotCode)) {
            throw new BusinessException(RobotDeviceErrorCode.DUPLICATE_ROBOT_CODE);
        }
        if (this.robotDeviceRepository.existsBySerialNumber(serialNumber)) {
            throw new BusinessException(RobotDeviceErrorCode.DUPLICATE_SERIAL_NUMBER);
        }

        final RobotDevice device = RobotDevice.builder()
                .id(this.uuidV7Generator.next())
                .robotCode(robotCode)
                .serialNumber(serialNumber)
                .name(name)
                .status(RobotDeviceStatus.OFFLINE)
                .build();

        final RobotDevice saved = this.robotDeviceRepository.save(device);

        this.outboxPublisher.publish(
                AGGREGATE_TYPE,
                saved.getId().toString(),
                CloudEventEnvelope.of(
                        this.uuidV7Generator.next().toString(),
                        SOURCE,
                        RobotDeviceTopics.ROBOT_DEVICE_STATE_V1,
                        OffsetDateTime.now(this.clock),
                        new RobotDeviceRegisteredPayload(
                                saved.getId(),
                                saved.getRobotCode(),
                                saved.getSerialNumber(),
                                saved.getName(),
                                saved.getStatus().name()
                        )
                ),
                saved.getId().toString(),
                null,
                null
        );

        log.info("로봇 디바이스 등록 완료: id={}, robotCode={}", saved.getId(), saved.getRobotCode());
        return RobotDeviceResponse.from(saved);
    }

    /**
     * 로봇 디바이스의 운영 상태를 변경하고 outbound broadcast 이벤트를 발행한다.
     *
     * <p>outbound topic 은 {@link RobotDeviceTopics#ROBOT_DEVICE_STATE_V1} (mqtt-bridge raw
     * input 인 {@code turtle.robot.status.v1} 과 분리).</p>
     *
     * @param deviceId  대상 디바이스 UUID
     * @param newStatus 변경할 상태
     * @return 상태 변경된 디바이스 응답 DTO
     * @throws BusinessException 디바이스를 찾을 수 없는 경우
     * @since 2026-05-10
     */
    @Transactional
    public RobotDeviceResponse changeStatus(final UUID deviceId, final RobotDeviceStatus newStatus) {
        Assert.notNull(deviceId, "deviceId는 필수입니다");
        Assert.notNull(newStatus, "newStatus는 필수입니다");

        final RobotDevice device = this.robotDeviceRepository.findById(deviceId)
                .orElseThrow(() -> new BusinessException(RobotDeviceErrorCode.DEVICE_NOT_FOUND));

        device.changeStatus(newStatus);

        this.outboxPublisher.publish(
                AGGREGATE_TYPE,
                device.getId().toString(),
                CloudEventEnvelope.of(
                        this.uuidV7Generator.next().toString(),
                        SOURCE,
                        RobotDeviceTopics.ROBOT_DEVICE_STATE_V1,
                        OffsetDateTime.now(this.clock),
                        new RobotDeviceStatusChangedPayload(
                                device.getId(),
                                device.getRobotCode(),
                                device.getStatus().name()
                        )
                ),
                device.getId().toString(),
                null,
                null
        );

        log.info("로봇 디바이스 상태 변경: id={}, status={}", device.getId(), device.getStatus());
        return RobotDeviceResponse.from(device);
    }

    /**
     * MQTT 텔레메트리 데이터로 디바이스 위치와 배터리 잔량을 갱신한다.
     *
     * <p>serialNumber 로 디바이스를 조회하여 텔레메트리를 반영한다.
     * 존재하지 않는 시리얼 번호이면 조용히 건너뛴다 (MQTT 이벤트 특성 상 유실 허용).</p>
     *
     * @param serialNumber   시리얼 번호
     * @param lat            위도
     * @param lng            경도
     * @param batteryPercent 배터리 잔량 (nullable)
     * @since 2026-05-10
     */
    @Override
    @Transactional
    public void updateTelemetry(
            final String serialNumber,
            final double lat,
            final double lng,
            final Integer batteryPercent
    ) {
        Assert.hasText(serialNumber, "serialNumber는 필수입니다");

        this.robotDeviceRepository.findBySerialNumber(serialNumber)
                .ifPresentOrElse(
                        device -> {
                            device.updateTelemetry(lat, lng, batteryPercent);
                            log.debug("텔레메트리 갱신: serialNumber={}, lat={}, lng={}", serialNumber, lat, lng);
                        },
                        () -> log.warn("텔레메트리 수신 — 미등록 시리얼 번호: {}", serialNumber)
                );
    }

    /**
     * 로봇 디바이스 등록 이벤트 페이로드.
     *
     * @param deviceId     디바이스 UUID
     * @param robotCode    로봇 식별 코드
     * @param serialNumber 하드웨어 시리얼 번호
     * @param name         표시명
     * @param status       초기 상태
     */
    public record RobotDeviceRegisteredPayload(
            UUID deviceId,
            String robotCode,
            String serialNumber,
            String name,
            String status
    ) {}

    /**
     * 로봇 디바이스 상태 변경 이벤트 페이로드.
     *
     * @param deviceId  디바이스 UUID
     * @param robotCode 로봇 식별 코드
     * @param status    변경된 상태
     */
    public record RobotDeviceStatusChangedPayload(
            UUID deviceId,
            String robotCode,
            String status
    ) {}
}
