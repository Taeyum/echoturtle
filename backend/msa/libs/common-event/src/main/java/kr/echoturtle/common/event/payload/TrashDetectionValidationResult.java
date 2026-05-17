package kr.echoturtle.common.event.payload;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * {@link TrashDetectionPayload} 검증 결과를 표현하는 Sealed 타입.
 *
 * <p>예외 대신 타입으로 성공/실패를 구분한다. 호출자는 패턴 매칭 또는 {@link #fold}로 처리한다.
 * {@link Valid} 는 검증을 통과한 payload 를, {@link Failure} 는 실패 분류 + 상세 메시지를 보유한다.</p>
 *
 * <p>{@link TopicParseResult} 패턴을 참조하여 일관된 Result 타입 계층을 유지한다.</p>
 *
 * @since 2026-05-17
 */
public sealed interface TrashDetectionValidationResult
        permits TrashDetectionValidationResult.Valid, TrashDetectionValidationResult.Failure {

    /**
     * 검증 성공 결과.
     *
     * @param payload 검증을 통과한 payload
     */
    record Valid(TrashDetectionPayload payload) implements TrashDetectionValidationResult {}

    /**
     * 검증 실패 결과.
     *
     * @param error   실패 분류
     * @param message 상세 오류 메시지
     */
    record Failure(ValidationError error, String message) implements TrashDetectionValidationResult {}

    /**
     * 성공이면 success 소비자, 실패이면 failure 소비자를 호출한다.
     *
     * @param onValid   성공 시 실행할 소비자
     * @param onFailure 실패 시 실행할 소비자
     */
    default void fold(final Consumer<Valid> onValid, final Consumer<Failure> onFailure) {
        switch (this) {
            case Valid v -> onValid.accept(v);
            case Failure f -> onFailure.accept(f);
        }
    }

    /**
     * 성공이면 성공 값을, 실패이면 실패 변환 결과를 동일 타입 T 로 반환한다.
     *
     * @param <T>       반환 타입
     * @param onValid   성공 시 변환 함수
     * @param onFailure 실패 시 변환 함수
     * @return 변환 결과
     */
    default <T> T map(
            final Function<Valid, T> onValid,
            final Function<Failure, T> onFailure) {
        return switch (this) {
            case Valid v -> onValid.apply(v);
            case Failure f -> onFailure.apply(f);
        };
    }
}
