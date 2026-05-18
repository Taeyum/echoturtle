package kr.echoturtle.notification.application;

import java.util.UUID;

/**
 * Push 구독 upsert 요청 커맨드 객체.
 *
 * <p>API 레이어에서 Application 레이어로 전달되는 불변 커맨드다.
 * {@link kr.echoturtle.notification.api.PushSubscriptionRequest} 를 domain-agnostic 파라미터로
 * 변환하여 서비스 계층에 전달한다.</p>
 *
 * @param userId         구독 소유 사용자 ID (인증 principal 에서 추출)
 * @param endpoint       브라우저 Push service endpoint URL
 * @param expirationTime 만료 시각 (epoch milliseconds); null 이면 만료 없음
 * @param p256dh         ECDH 공개 키 (base64url)
 * @param auth           인증 시크릿 (base64url)
 * @since 2026-05-17
 */
public record PushSubscriptionUpsertCommand(
        UUID userId,
        String endpoint,
        Long expirationTime,
        String p256dh,
        String auth
) {
}
