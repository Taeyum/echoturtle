package kr.echoturtle.monolithicapp.robotcollection.domain;

/**
 * 수거 쓰레기 분류 유형 열거형.
 *
 * <p>수거 이벤트 기록 및 히트맵 타일 집계 시 사용하는 분류 기준이다.
 * 외부 요청 문자열은 {@link #valueOf(String)} 검증을 통과한 값만 허용한다.</p>
 *
 * @since 2026-04-23
 */
public enum TrashType {

    /** 플라스틱 쓰레기. */
    PLASTIC,

    /** 금속 쓰레기. */
    METAL,

    /** 종이 쓰레기. */
    PAPER,

    /** 유리 쓰레기. */
    GLASS,

    /** 음식물·유기물 쓰레기. */
    ORGANIC,

    /** 위 분류에 해당하지 않는 기타 쓰레기. */
    OTHER
}
