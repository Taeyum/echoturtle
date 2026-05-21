package kr.echoturtle.monolithicapp.notification.api.dto;

import kr.echoturtle.monolithicapp.notification.application.dto.PushSubscriptionResult;

import java.util.UUID;

/**
 * 푸시 구독 저장 결과 응답 DTO.
 *
 * <p>FE {@code pushSubscription.ts} 의 {@code subscriptionId} 필드와 1:1 정합한다.</p>
 *
 * @param subscriptionId 저장된 구독 ID (FE 가 localStorage 에 보관)
 * @param message        사용자 표시용 한국어 메시지
 * @since 2026-05-07
 */
public record PushSubscriptionResponse(UUID subscriptionId, String message) {

    /**
     * 구독 ID 로부터 응답 DTO 를 생성한다.
     *
     * @param id 저장된 구독 ID
     * @return PushSubscriptionResponse 인스턴스
     * @since 2026-05-07
     */
    public static PushSubscriptionResponse of(final UUID id) {
        return new PushSubscriptionResponse(id, "구독 정보가 저장되었습니다.");
    }

    /**
     * application result 로부터 응답 DTO 를 생성한다.
     *
     * @param result 푸시 구독 저장 결과
     * @return PushSubscriptionResponse 인스턴스
     * @since 2026-05-07
     */
    public static PushSubscriptionResponse from(final PushSubscriptionResult result) {
        return of(result.subscriptionId());
    }
}
