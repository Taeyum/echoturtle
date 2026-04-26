package kr.echoturtle.monolithicapp.notification.api.dto;

/**
 * 알림 액션(읽음 처리, 전체 읽음) 응답 DTO.
 *
 * <p>stub 단계에서는 {@link #ok()} factory를 통해 항상 {@code success: true}를 반환한다.</p>
 *
 * @param success 처리 성공 여부
 * @since 2026-04-27
 */
public record NotificationActionResponse(boolean success) {

    /**
     * 성공 응답을 생성한다.
     *
     * @return {@code success: true} 응답
     * @since 2026-04-27
     */
    public static NotificationActionResponse ok() {
        return new NotificationActionResponse(true);
    }
}
