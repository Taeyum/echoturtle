package kr.echoturtle.engagement.domain;

/**
 * 로봇 수거 집계용 쓰레기 종류를 정의한다.
 *
 * <p>robot-collection-service 가 발행하는 {@code turtle.collection.recorded.v1} 이벤트에서
 * 사용하는 6종 분류이다.
 * IoT vision 기반 9종인 {@link TrashReportType} 과 혼용을 금지한다.</p>
 *
 * <p>robot-collection 도메인 의존을 방지하기 위해 engagement-service 내부에 별도 정의한다.
 * wire 값은 {@code ce_data.trashType} 필드의 문자열과 1:1 대응한다.</p>
 *
 * @since 2026-05-13
 */
public enum TrashType {

    /** 플라스틱류를 나타낸다. */
    PLASTIC,

    /** 금속류를 나타낸다. */
    METAL,

    /** 종이류를 나타낸다. */
    PAPER,

    /** 유리류를 나타낸다. */
    GLASS,

    /** 유기물류를 나타낸다. */
    ORGANIC,

    /** 분류 불가 기타를 나타낸다. */
    OTHER
}
