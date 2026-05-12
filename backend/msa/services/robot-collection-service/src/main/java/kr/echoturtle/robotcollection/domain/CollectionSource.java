package kr.echoturtle.robotcollection.domain;

/**
 * 수거 이벤트 발생 출처 열거형.
 *
 * <p>V001 DDL {@code source_chk} CHECK 제약과 동일한 값 집합을 유지한다.
 * ROBOT_AUTO 는 로봇 자동 수거, CITIZEN_REPORT 는 시민 신고 수거를 나타낸다.</p>
 *
 * @since 2026-05-12
 */
public enum CollectionSource {

    /** 로봇이 자율 수거한 이벤트. robot_id 가 반드시 존재해야 한다. */
    ROBOT_AUTO,

    /** 시민이 신고하여 수거된 이벤트. user_id 가 반드시 존재해야 한다. */
    CITIZEN_REPORT
}
