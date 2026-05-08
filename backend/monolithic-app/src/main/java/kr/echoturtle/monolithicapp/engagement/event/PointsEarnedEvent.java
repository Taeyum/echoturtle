package kr.echoturtle.monolithicapp.engagement.event;

import java.util.UUID;

/**
 * 포인트 적립 완료 이벤트.
 *
 * <p>AFTER_COMMIT phase — {@code PointsEarnedNotifier}가 포인트 적립 알림을 발송한다.</p>
 * <p>알림 발송 실패가 포인트 적립 트랜잭션을 롤백시키지 않도록 이벤트로 분리한다 (ADR-986 패턴).</p>
 *
 * @param raidId       적립의 기준이 된 레이드 ID
 * @param userId       알림 수신 대상 사용자 ID
 * @param earnedPoints 적립된 포인트 수
 * @param source       적립 출처 식별자 (예: {@code "PARTICIPATION_APPLIED"})
 * @since 2026-05-08
 */
public record PointsEarnedEvent(
        UUID raidId,
        UUID userId,
        int earnedPoints,
        String source
) {
}
