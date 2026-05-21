package kr.echoturtle.engagement.domain;

/**
 * 참여 신청 시점의 계정 상태를 나타내는 열거형.
 *
 * <p>BR-RAID-007: actorStateAtCreation 기준으로 보상 지급 여부를 판정한다.
 * {@link #GUEST}는 보상 제외, {@link #REGISTERED}는 보상 지급 대상이다.</p>
 *
 * @since 2026-05-11
 */
public enum ActorState {

    /** 비회원(게스트) 세션 — 보상 제외. */
    GUEST,

    /** 가입 완료 회원 — 보상 지급 대상. */
    REGISTERED;

    /**
     * Gateway 가 주입하는 X-Account-State 헤더 값을 ActorState 로 변환한다.
     *
     * <p>"GUEST" 값이면 {@link #GUEST}, 그 외 모든 값(null 포함)은 {@link #REGISTERED} 로 매핑한다.</p>
     *
     * @param accountState Gateway 에서 주입된 계정 상태 문자열 (null 허용)
     * @return 해당하는 ActorState
     * @since 2026-05-11
     */
    public static ActorState fromAccountState(final String accountState) {
        if ("GUEST".equalsIgnoreCase(accountState)) {
            return GUEST;
        }
        return REGISTERED;
    }
}
