package kr.echoturtle.notification.application;

import kr.echoturtle.notification.domain.UpsertOutcome;

import java.util.UUID;

/**
 * Push 구독 upsert 서비스 처리 결과.
 *
 * <p>서비스 계층이 API 레이어로 반환하는 불변 결과 객체다.
 * {@link UpsertOutcome} 의 sealed 타입과 저장된 구독 ID 를 함께 포함한다.</p>
 *
 * @param subscriptionId 저장된 구독 UUID
 * @param outcome        upsert 결과 ({@link UpsertOutcome.Inserted} 또는 {@link UpsertOutcome.Updated})
 * @since 2026-05-17
 */
public record PushSubscriptionResult(
        UUID subscriptionId,
        UpsertOutcome outcome
) {
}
