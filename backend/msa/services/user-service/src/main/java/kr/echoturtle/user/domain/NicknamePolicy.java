package kr.echoturtle.user.domain;

import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 닉네임 정책(형식 검증 + 정규화)을 캡슐화한다.
 *
 * <p>허용 형식: 한글({@code 가-힣}) · 영문({@code a-zA-Z}) · 숫자({@code 0-9}) 조합, 2~10자.
 * 정규식 {@code ^[가-힣a-zA-Z0-9]{2,10}$}을 {@code static final Pattern}으로 컴파일 캐시하여
 * 반복 호출 성능을 보장한다.</p>
 *
 * <p>검증 결과는 Sealed {@link ValidationResult}로 반환하므로
 * 호출자는 예외 없이 {@code switch} pattern matching으로 성공/실패 분기를 처리한다.</p>
 *
 * @since 2026-05-17
 */
@Component
public class NicknamePolicy {

    private static final Pattern NICKNAME_PATTERN =
            Pattern.compile("^[가-힣a-zA-Z0-9]{2,10}$");

    /**
     * 닉네임 형식 검증 결과를 나타내는 Sealed 인터페이스.
     *
     * <p>성공이면 {@link Success}, 실패이면 {@link Failure}만 허용된다.
     * 컴파일러가 exhaustiveness를 보장하므로 {@code switch}에서 default 분기가 불필요하다.</p>
     *
     * @since 2026-05-17
     */
    public sealed interface ValidationResult
            permits ValidationResult.Success, ValidationResult.Failure {

        /**
         * 형식 검증에 성공한 경우를 나타낸다.
         *
         * @param normalizedNickname 정규화된 닉네임 (trim 처리 완료)
         */
        record Success(String normalizedNickname) implements ValidationResult {}

        /**
         * 형식 검증에 실패한 경우를 나타낸다.
         *
         * @param error 실패 원인
         */
        record Failure(NicknameFormatError error) implements ValidationResult {}
    }

    /**
     * 닉네임의 앞뒤 공백을 제거하여 반환한다.
     *
     * @param nickname 원본 닉네임 (null 허용 — null이면 null 반환)
     * @return trim 처리된 닉네임
     */
    public String normalize(final String nickname) {
        if (nickname == null) {
            return null;
        }
        return nickname.trim();
    }

    /**
     * 정규화된 닉네임의 형식을 검증한다.
     *
     * <p>허용 패턴: {@code ^[가-힣a-zA-Z0-9]{2,10}$}.
     * 검증 전에 {@link #normalize(String)}를 먼저 호출할 것을 권장한다.</p>
     *
     * @param nickname 검증할 닉네임 (null이면 Failure 반환)
     * @return 검증 성공 시 {@link ValidationResult.Success}, 실패 시 {@link ValidationResult.Failure}
     */
    public ValidationResult validateFormat(final String nickname) {
        if (nickname == null || !NICKNAME_PATTERN.matcher(nickname).matches()) {
            return new ValidationResult.Failure(NicknameFormatError.INVALID_FORMAT);
        }
        return new ValidationResult.Success(nickname);
    }
}
