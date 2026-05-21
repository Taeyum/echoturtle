package kr.echoturtle.monolithicapp.iot.domain.vo;

/**
 * 쓰레기 검출 상태 enum — TrashDetection status 필드에 대응한다.
 *
 * <ul>
 *   <li>{@code DETECTED} — 카메라가 쓰레기를 처음 인식한 상태</li>
 *   <li>{@code TRACKED} — 동일 쓰레기를 연속으로 추적 중인 상태</li>
 *   <li>{@code LOST} — 추적이 끊겨 소실된 상태</li>
 * </ul>
 *
 * @since 2026-05
 */
public enum DetectionStatus {

    DETECTED,
    TRACKED,
    LOST;

    /**
     * IoT payload 문자열(대소문자 무관)을 DetectionStatus로 변환한다.
     *
     * @param value IoT payload status 필드 값
     * @return 대응하는 DetectionStatus
     * @throws IllegalArgumentException 매핑되지 않는 값인 경우
     * @since 2026-05
     */
    public static DetectionStatus from(final String value) {
        return DetectionStatus.valueOf(value.toUpperCase());
    }
}
