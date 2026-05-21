package kr.echoturtle.notification.api;

import java.util.UUID;

/**
 * Push 구독 등록/갱신 응답 DTO.
 *
 * <p>upsert 결과로 반환되는 구독 ID 와 처리 결과 메시지를 담는다.</p>
 *
 * @param subscriptionId 저장된 구독의 UUID (신규 삽입 또는 기존 갱신 row 의 ID)
 * @param message        처리 결과 안내 메시지
 * @since 2026-05-17
 */
public record PushSubscriptionResponse(
        UUID subscriptionId,
        String message
) {

    /** 구독 저장 성공 시 반환되는 고정 메시지. */
    public static final String DEFAULT_MESSAGE = "구독 정보가 저장되었습니다.";

    /**
     * 저장된 구독 ID 와 기본 안내 메시지로 응답 DTO 를 생성한다.
     *
     * @param subscriptionId 저장된 구독 UUID
     * @return 기본 메시지가 포함된 응답 DTO
     * @since 2026-05-17
     */
    public static PushSubscriptionResponse of(final UUID subscriptionId) {
        return new PushSubscriptionResponse(subscriptionId, DEFAULT_MESSAGE);
    }
}
