package kr.echoturtle.monolithicapp.notification.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kr.echoturtle.monolithicapp.notification.application.dto.PushSubscriptionUpsertCommand;

import java.util.UUID;

/**
 * 브라우저 PushSubscription 등록/갱신 요청 DTO.
 *
 * <p>DTO 단계에서 {@code @Pattern} 으로 1차 차단하고,
 * service 단계에서 URI parse / scheme / host / expirationTime 의 2차 검증을 수행한다.</p>
 *
 * @param endpoint       브라우저 Push service endpoint URL (https 필수)
 * @param expirationTime PushSubscription.expirationTime (epoch millis); null 허용
 * @param keys           구독 키쌍 (p256dh / auth)
 * @since 2026-05-07
 */
public record PushSubscriptionRequest(
        @NotBlank
        @Size(min = 1, max = 2048)
        @Pattern(regexp = "^https://.+", message = "endpoint must use https scheme")
        String endpoint,

        Long expirationTime,

        @NotNull @Valid Keys keys
) {

    /**
     * 구독 키쌍 DTO.
     *
     * @param p256dh 구독 공개 키 (base64url)
     * @param auth   구독 인증 시크릿 (base64url)
     * @since 2026-05-07
     */
    public record Keys(
            @NotBlank
            @Size(min = 1, max = 200)
            @Pattern(regexp = "^[A-Za-z0-9_-]+={0,2}$", message = "p256dh must be base64url")
            String p256dh,

            @NotBlank
            @Size(min = 1, max = 100)
            @Pattern(regexp = "^[A-Za-z0-9_-]+={0,2}$", message = "auth must be base64url")
            String auth
    ) {
    }

    /**
     * 요청 DTO 를 application command 로 변환한다.
     *
     * @param userId 인증된 사용자 ID
     * @return PushSubscriptionUpsertCommand
     * @since 2026-05-07
     */
    public PushSubscriptionUpsertCommand toCommand(final UUID userId) {
        return new PushSubscriptionUpsertCommand(
                userId,
                this.endpoint,
                this.expirationTime,
                this.keys().p256dh(),
                this.keys().auth()
        );
    }
}
