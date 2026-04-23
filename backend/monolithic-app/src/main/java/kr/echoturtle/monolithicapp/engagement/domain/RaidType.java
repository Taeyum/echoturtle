package kr.echoturtle.monolithicapp.engagement.domain;

/**
 * 레이드 유형을 나타내는 열거형.
 *
 * <ul>
 *   <li>{@link #OFFICIAL} — 관리자가 생성한 공식 레이드</li>
 *   <li>{@link #CITIZEN} — 일반 사용자가 생성한 시민 레이드</li>
 * </ul>
 *
 * @since 2026-04-23
 */
public enum RaidType {

    /** 관리자(시스템)가 생성한 공식 레이드. */
    OFFICIAL,

    /** 일반 사용자가 생성한 시민 주도 레이드. */
    CITIZEN
}
