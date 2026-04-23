package kr.echoturtle.monolithicapp.engagement.domain;

/**
 * 참여 신청 시점의 계정 상태를 나타내는 열거형.
 *
 * <p>BR-RAID-007: actorStateAtCreation 기준으로 보상 지급 여부를 판정한다.
 * {@link #GUEST} 는 보상 제외, {@link #REGISTERED} 는 보상 지급 대상이다.</p>
 *
 * @since 2026-04-23
 */
public enum ActorState {

    /** 비회원(게스트) 세션 — 보상 제외. */
    GUEST,

    /** 가입 완료 회원 — 보상 지급 대상. */
    REGISTERED
}
