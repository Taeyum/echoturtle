package kr.echoturtle.mqttbridge.domain;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * MQTT 토픽 파싱 결과를 표현하는 Sealed 타입.
 *
 * <p>예외 대신 타입으로 성공/실패를 구분하여 호출자가 패턴 매칭으로 처리한다.
 * {@link Success} 는 파싱된 {@link ParsedIotTopic} 을, {@link Failure} 는 오류 사유를 보유한다.</p>
 *
 * @since 2026-05-17
 */
public sealed interface TopicParseResult permits TopicParseResult.Success, TopicParseResult.Failure {

    /**
     * 파싱 성공 결과.
     *
     * @param topic 파싱 완료된 토픽 정보
     */
    record Success(ParsedIotTopic topic) implements TopicParseResult {}

    /**
     * 파싱 실패 결과.
     *
     * @param reason 실패 사유 (구조화된 식별자)
     * @param detail 상세 메시지
     */
    record Failure(String reason, String detail) implements TopicParseResult {}

    /**
     * 성공이면 success 소비자, 실패이면 failure 소비자를 호출한다.
     *
     * @param onSuccess 성공 시 실행할 소비자
     * @param onFailure 실패 시 실행할 소비자
     */
    default void fold(final Consumer<Success> onSuccess, final Consumer<Failure> onFailure) {
        switch (this) {
            case Success s -> onSuccess.accept(s);
            case Failure f -> onFailure.accept(f);
        }
    }

    /**
     * 성공이면 성공 값을 변환하고, 실패이면 실패 변환 함수를 적용하여 동일 타입 T 를 반환한다.
     *
     * @param <T>       반환 타입
     * @param onSuccess 성공 시 변환 함수
     * @param onFailure 실패 시 변환 함수
     * @return 변환 결과
     */
    default <T> T map(
            final Function<Success, T> onSuccess,
            final Function<Failure, T> onFailure) {
        return switch (this) {
            case Success s -> onSuccess.apply(s);
            case Failure f -> onFailure.apply(f);
        };
    }
}
