package kr.echoturtle.monolithicapp.notification.application.dto;

import java.util.Objects;
import java.util.UUID;

/**
 * 푸시 구독 등록/갱신 application command.
 *
 * <p>API 계층의 {@code PushSubscriptionRequest} 가 변환하여 application service 에 전달한다.
 * {@code expirationTime} 은 FE 전달 epoch millis 원본이며, service 단계에서 {@code OffsetDateTime} 으로 변환한다.</p>
 *
 * @param userId         구독 소유 사용자 ID
 * @param endpoint       브라우저 Push service endpoint URL
 * @param expirationTime FE 전달 epoch millis; null 허용
 * @param p256dh         구독 공개 키 (base64url)
 * @param auth           구독 인증 시크릿 (base64url)
 * @since 2026-05-07
 */
public record PushSubscriptionUpsertCommand(
        UUID userId,
        String endpoint,
        Long expirationTime,
        String p256dh,
        String auth
) {
    public PushSubscriptionUpsertCommand {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(endpoint, "endpoint must not be null");
        Objects.requireNonNull(p256dh, "p256dh must not be null");
        Objects.requireNonNull(auth, "auth must not be null");
    }
}
