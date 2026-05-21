package kr.echoturtle.user.domain;

/**
 * 닉네임 형식 검증 실패를 나타내는 도메인 에러.
 *
 * <p>{@link NicknamePolicy#validateFormat(String)}의 실패 분기에서 사용된다.
 * {@link NicknamePolicy.ValidationResult}의 failure 케이스 페이로드로 반환된다.</p>
 *
 * @since 2026-05-17
 */
public enum NicknameFormatError {

    /**
     * 닉네임이 정규식 {@code ^[가-힣a-zA-Z0-9]{2,10}$}를 통과하지 못한 경우.
     * 길이 미달(2자 미만), 길이 초과(10자 초과), 허용하지 않는 문자(특수문자 등)를 모두 포함한다.
     */
    INVALID_FORMAT
}
