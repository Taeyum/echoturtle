package kr.echoturtle.monolithicapp.iot.domain.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * IoT 디바이스 식별자 값 객체 — MQTT topic 경로에 포함되는 슬러그.
 *
 * <p>디바이스 식별자 명명 규약: ASCII slug {@code ^[a-z0-9][a-z0-9-]{2,31}$}.</p>
 *
 * @param value 디바이스 식별자 문자열 (3~32자 소문자/숫자/하이픈)
 * @since 2026-05
 */
public record DeviceId(
        @NotBlank
        @Size(min = 3, max = 32)
        @Pattern(regexp = "^[a-z0-9][a-z0-9-]{2,31}$")
        String value
) {

    /**
     * 문자열로부터 DeviceId를 생성한다.
     *
     * @param value 디바이스 식별자 문자열
     * @return DeviceId 인스턴스
     */
    public static DeviceId of(final String value) {
        return new DeviceId(value);
    }
}
