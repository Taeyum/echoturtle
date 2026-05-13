package kr.echoturtle.robotcollection.domain;

/**
 * 수거 이벤트 발생 출처 열거형.
 *
 * <p>V005 DDL {@code source_chk} CHECK 제약과 동일한 값 집합을 유지한다.
 * ROBOT_AUTO 는 IoT 로봇이 자율 수거한 이벤트를 나타낸다.</p>
 *
 * @since 2026-05-12
 */
public enum CollectionSource {

    /** 로봇이 자율 수거한 이벤트. robot_id 가 반드시 존재해야 한다. */
    ROBOT_AUTO
}
