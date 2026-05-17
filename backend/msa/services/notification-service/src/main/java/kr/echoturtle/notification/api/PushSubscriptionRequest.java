package kr.echoturtle.notification.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Push 구독 등록/갱신 요청 DTO.
 *
 * <p>브라우저의 {@code PushSubscription} 객체 구조를 그대로 수신한다.
 * Bean Validation 은 HTTP 레이어에서 수행하며, endpoint scheme/host 검증 등
 * 도메인 의미론 검증은 {@link kr.echoturtle.notification.application.PushSubscriptionService} 에서 수행한다.</p>
 *
 * @param endpoint       브라우저 Push service endpoint URL (https 로 시작, 최대 2048자)
 * @param expirationTime 구독 만료 시각 (epoch milliseconds); null 이면 만료 없음
 * @param keys           구독 암호화 키쌍
 * @since 2026-05-17
 */
public record PushSubscriptionRequest(

        @NotBlank(message = "endpoint 는 필수입니다")
        @Pattern(regexp = "^https://.+", message = "endpoint 는 https:// 로 시작해야 합니다")
        @Size(max = 2048, message = "endpoint 는 2048자를 초과할 수 없습니다")
        String endpoint,

        Long expirationTime,

        @NotNull(message = "keys 는 필수입니다")
        @Valid
        Keys keys

) {

    /**
     * Push 구독 암호화 키쌍.
     *
     * @param p256dh ECDH 공개 키 (base64url 인코딩)
     * @param auth   인증 시크릿 (base64url 인코딩)
     * @since 2026-05-17
     */
    public record Keys(

            @NotBlank(message = "keys.p256dh 는 필수입니다")
            @Pattern(
                    regexp = "^[A-Za-z0-9_-]+=*$",
                    message = "keys.p256dh 는 base64url 형식이어야 합니다"
            )
            String p256dh,

            @NotBlank(message = "keys.auth 는 필수입니다")
            @Pattern(
                    regexp = "^[A-Za-z0-9_-]+=*$",
                    message = "keys.auth 는 base64url 형식이어야 합니다"
            )
            String auth

    ) {
    }
}
