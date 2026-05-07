package kr.echoturtle.monolithicapp.notification.application.port;

import java.util.UUID;

/**
 * Web Push 발송 직전 사용자의 알림 선호도를 평가하는 port.
 *
 * <p>발송 시점의 최신 선호도를 기준으로 평가한다.
 * in-app 알림이 이미 생성된 이후라도 사용자가 preference 를 변경했으면 Web Push 는 발송하지 않는다.</p>
 *
 * @since 2026-05-07
 */
public interface NotificationPreferenceQueryPort {

    /**
     * 사용자가 Web Push 를 허용하고, 해당 알림 type 도 활성화되어 있는지 반환한다.
     *
     * <p>preference 가 미존재하면 안전 측 fallback({@code false}) 을 반환한다.</p>
     *
     * @param userId 사용자 ID
     * @param type   알림 타입 문자열 (예: {@code "RAID_END"}, {@code "POINTS_EARNED"})
     * @return Web Push 발송이 허용되면 true
     */
    boolean isWebPushAllowed(UUID userId, String type);
}
