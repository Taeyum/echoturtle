package kr.echoturtle.common.event;

import java.time.OffsetDateTime;

/**
 * CloudEvents 1.0 명세를 따르는 이벤트 봉투 레코드.
 *
 * <p>MSA 서비스 간 이벤트 교환의 최상위 계약을 정의한다.
 * specversion 은 항상 "1.0" 이며, source 는 {@code /turtle/{service-name}} 형식을 따른다.</p>
 * <p>data 필드는 직렬화 대상 도메인 이벤트 페이로드 객체를 담는다.
 * {@code null} 값은 허용하지 않으며 발행 전 검증이 필요하다.</p>
 *
 * @param id              이벤트 고유 식별자 (UUIDv7 권장)
 * @param source          이벤트 발원지 URI ({@code /turtle/{service-name}} 형식)
 * @param specversion     CloudEvents 명세 버전 (고정값: {@code "1.0"})
 * @param type            이벤트 유형 식별자 (예: {@code user.promoted.v1})
 * @param datacontenttype 페이로드 미디어 타입 (기본값: {@code "application/json"})
 * @param time            이벤트 발생 시각 (UTC 또는 KST OffsetDateTime)
 * @param data            도메인 이벤트 페이로드 (직렬화 가능한 객체)
 * @since 2026-05-10
 */
public record CloudEventEnvelope(
        String id,
        String source,
        String specversion,
        String type,
        String datacontenttype,
        OffsetDateTime time,
        Object data
) {

    /**
     * CloudEvents 1.0 명세 버전 상수.
     */
    public static final String SPEC_VERSION = "1.0";

    /**
     * 기본 데이터 콘텐츠 타입.
     */
    public static final String DEFAULT_CONTENT_TYPE = "application/json";

    /**
     * 도메인 이벤트 발행을 위한 표준 봉투를 생성한다.
     *
     * <p>specversion 과 datacontenttype 은 CloudEvents 1.0 표준 기본값으로 고정된다.</p>
     *
     * @param id     이벤트 고유 식별자
     * @param source 이벤트 발원지 URI
     * @param type   이벤트 유형 식별자
     * @param time   이벤트 발생 시각
     * @param data   도메인 이벤트 페이로드
     * @return 표준 필드가 채워진 {@link CloudEventEnvelope} 인스턴스
     */
    public static CloudEventEnvelope of(
            String id,
            String source,
            String type,
            OffsetDateTime time,
            Object data
    ) {
        return new CloudEventEnvelope(id, source, SPEC_VERSION, type, DEFAULT_CONTENT_TYPE, time, data);
    }
}
