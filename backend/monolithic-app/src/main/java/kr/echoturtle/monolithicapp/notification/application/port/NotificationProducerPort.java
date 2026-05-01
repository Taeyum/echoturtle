package kr.echoturtle.monolithicapp.notification.application.port;

import java.util.UUID;

/**
 * 외부 도메인이 알림 생성을 위탁하는 facade. 모든 public 메서드는 호출자의 트랜잭션 안에서만 동작한다.
 *
 * <p>구현체는 {@code PROPAGATION_MANDATORY} 전파를 사용한다.
 * 활성 트랜잭션이 없는 컨텍스트에서 호출하면
 * {@link org.springframework.transaction.IllegalTransactionStateException}이 즉시 발생한다.</p>
 *
 * <p>외부 도메인은 이 인터페이스만 의존한다. 구현체 클래스를 직접 import하는 것은 금지된다.</p>
 *
 * @since 2026-04-28
 */
public interface NotificationProducerPort {

    /**
     * 레이드 종료 알림을 생성한다.
     *
     * <p>사용자의 레이드 종료 알림 토글이 off인 경우 알림을 생성하지 않고 조용히 반환한다.
     * 동일 {@code (userId, raidId)} 조합으로 이미 알림이 존재하면 idempotent 처리된다.</p>
     *
     * @param raidId            종료된 레이드 ID
     * @param participantUserId 알림 수신 대상 참여자 사용자 ID
     * @since 2026-04-28
     */
    void createRaidStartReminder(UUID raidId, UUID participantUserId, int reminderHours);

    void createRaidStart(UUID raidId, UUID participantUserId);

    void createRaidEnd(UUID raidId, UUID participantUserId);

    void createRaidCancelled(UUID raidId, UUID participantUserId);

    void createParticipationApproved(UUID participationId, UUID raidId, UUID userId);

    /**
     * 포인트 적립 알림을 생성한다.
     *
     * <p>사용자의 포인트 적립 알림 토글이 off인 경우 알림을 생성하지 않고 조용히 반환한다.
     * 동일 {@code (userId, raidId, source)} 조합으로 이미 알림이 존재하면 idempotent 처리된다.</p>
     *
     * @param raidId       적립의 기준이 된 레이드 ID
     * @param userId       알림 수신 대상 사용자 ID
     * @param earnedPoints 적립된 포인트 수
     * @param source       적립 출처 식별자 (예: {@code "PARTICIPATION_APPLIED"})
     * @since 2026-04-28
     */
    void createPointsEarned(UUID raidId, UUID userId, int earnedPoints, String source);
}
