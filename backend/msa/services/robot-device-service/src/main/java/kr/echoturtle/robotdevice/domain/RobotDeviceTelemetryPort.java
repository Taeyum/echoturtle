package kr.echoturtle.robotdevice.domain;

/**
 * 외부 텔레메트리 수신 처리 Port 인터페이스.
 *
 * <p>MQTT 브릿지 서비스가 발행하는 텔레메트리 이벤트를 SoR에 반영하는 계약을 정의한다.</p>
 * <p>구현체는 {@code application} 계층의 {@code RobotDeviceCommandService}가 담당한다.</p>
 *
 * @since 2026-05-10
 */
public interface RobotDeviceTelemetryPort {

    /**
     * MQTT 텔레메트리 데이터로 디바이스 위치와 배터리 잔량을 갱신한다.
     *
     * @param serialNumber   시리얼 번호
     * @param lat            위도
     * @param lng            경도
     * @param batteryPercent 배터리 잔량 (nullable)
     */
    void updateTelemetry(String serialNumber, double lat, double lng, Integer batteryPercent);
}
