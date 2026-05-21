package kr.echoturtle.robotcollection.infrastructure.persistence.enums;

/**
 * raid_view projection 의 레이드 유형 열거형.
 *
 * <p>engagement-service 의 {@code engagement.raids.raid_type} CHECK 제약과 1:1 정합한다.
 * {@code OFFICIAL} 유형 raid 에 연결된 trash_detection 이 누적 공식 수거 건수 집계 대상이다.</p>
 *
 * @since 2026-05-16
 */
public enum RaidType {

    /** 관리자(시스템)가 생성한 공식 레이드. 누적 공식 수거 집계 대상. */
    OFFICIAL,

    /** 일반 사용자가 생성한 시민 주도 레이드. */
    CITIZEN
}
