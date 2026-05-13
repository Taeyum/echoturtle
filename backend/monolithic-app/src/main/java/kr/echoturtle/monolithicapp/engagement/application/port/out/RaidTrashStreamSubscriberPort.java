package kr.echoturtle.monolithicapp.engagement.application.port.out;

import java.util.UUID;

/**
 * 레이드 쓰레기 검출 stream 구독 adapter 를 추상화하는 outbound port.
 *
 * <p>Phase 1 단일 pod 구성에서는 in-memory registry 를 직접 조회하므로 별도 구현체가 필요 없다.
 * 수평 확장 시 Redis Pub/Sub subscriber adapter 가 본 port 를 구현한다.</p>
 *
 * @since 2026-05
 */
public interface RaidTrashStreamSubscriberPort {

    /**
     * 특정 레이드 stream 을 구독한다.
     *
     * @param raidId 구독 대상 레이드 ID
     * @since 2026-05
     */
    void subscribe(UUID raidId);

    /**
     * 특정 레이드 stream 구독을 해제한다.
     *
     * @param raidId 구독 해제 대상 레이드 ID
     * @since 2026-05
     */
    void unsubscribe(UUID raidId);
}
