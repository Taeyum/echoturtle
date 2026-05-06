package kr.echoturtle.monolithicapp.notification.application.dto;

import java.util.UUID;

/**
 * 푸시 구독 저장 결과 application result.
 *
 * <p>API 계층의 {@code PushSubscriptionResponse} 가 본 result 를 받아 응답 DTO 로 변환한다.</p>
 *
 * @param subscriptionId 저장된 구독의 ID
 * @since 2026-05-07
 */
public record PushSubscriptionResult(UUID subscriptionId) {

    /**
     * 구독 ID 로부터 result 를 생성한다.
     *
     * @param id 저장된 구독 ID
     * @return PushSubscriptionResult 인스턴스
     * @since 2026-05-07
     */
    public static PushSubscriptionResult of(final UUID id) {
        return new PushSubscriptionResult(id);
    }
}
