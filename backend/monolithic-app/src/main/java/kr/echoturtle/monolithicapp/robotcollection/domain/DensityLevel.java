package kr.echoturtle.monolithicapp.robotcollection.domain;

/**
 * 히트맵 타일 밀도 등급 열거형 — 수거 횟수 기준으로 타일 시각화 강도를 구분한다.
 *
 * <p>String 리터럴 대신 enum을 사용하여 외부 임의값 입력을 차단한다.</p>
 *
 * @since 2026-04-23
 */
public enum DensityLevel {

    /** 낮은 밀도 (count 5 미만). */
    LOW,

    /** 중간 밀도 (count 5 이상 20 미만). */
    MEDIUM,

    /** 높은 밀도 (count 20 이상). */
    HIGH
}
