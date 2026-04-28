package kr.echoturtle.monolithicapp.notification.application.port;

import kr.echoturtle.monolithicapp.notification.application.exception.RateLimitedException;

import java.util.UUID;

/**
 * 사용자별 요청 빈도 제한 포트.
 *
 * <p>인프라 구현체({@code NotificationRateLimiter})를 application 계층에 노출하는 Port 인터페이스.
 * Controller는 이 인터페이스에만 의존하여 의존성 방향을 준수한다.</p>
 *
 * @since 2026-04-28
 */
public interface RateLimiterPort {

    /**
     * 사용자별 빈도 제한을 검사하고 초과하면 예외를 던진다.
     *
     * @param userId        요청 사용자 ID
     * @param action        빈도 제한 대상 액션 식별자
     * @param capacity      허용 최대 요청 수
     * @param windowSeconds 슬라이딩 윈도우 크기(초)
     * @throws RateLimitedException 빈도 제한 초과 시
     */
    void check(UUID userId, String action, int capacity, int windowSeconds);
}
