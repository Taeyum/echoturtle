package kr.echoturtle.monolithicapp.notification.application.port;

import java.util.Optional;

/**
 * 알림 생성 포트 — 외부 도메인이 인앱 알림 생성 계약을 통해 호출하는 인터페이스.
 *
 * <p>구현체는 {@code PROPAGATION_MANDATORY} 트랜잭션 전파를 사용하므로
 * 반드시 기존 트랜잭션 안에서만 호출해야 한다.</p>
 *
 * @since 2026-04-28
 */
public interface NotificationCommandPort {

    /**
     * 인앱 알림을 생성한다.
     *
     * <p>동일 {@code (user_id, dedup_key)}로 이미 알림이 존재하면 중복 삽입을 건너뛰고
     * {@code Optional.empty()}를 반환한다 (idempotent upsert).</p>
     *
     * @param cmd 알림 생성 커맨드
     * @return 생성된 알림 ID; 중복으로 무시된 경우 empty
     * @throws IllegalArgumentException cmd.payload에 {@code "v"} 키가 포함된 경우
     * @since 2026-04-28
     */
    Optional<NotificationId> createInApp(CreateInAppCommand cmd);
}
