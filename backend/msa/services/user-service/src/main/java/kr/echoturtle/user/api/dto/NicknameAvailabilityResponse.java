package kr.echoturtle.user.api.dto;

/**
 * 닉네임 사용 가능 여부 응답 DTO.
 *
 * <p>frontend 호출 contract: {@code {"available": boolean}}.
 * {@code available=true}이면 현재 로그인 사용자가 해당 닉네임을 사용할 수 있음을 의미한다.
 * 형식 위반(정규식 불일치)이거나 다른 사용자가 이미 사용 중이면 {@code available=false}를 반환한다.</p>
 *
 * @param available 닉네임 사용 가능 여부
 * @since 2026-05-17
 */
public record NicknameAvailabilityResponse(boolean available) {

    /**
     * 사용 가능한 닉네임 응답 인스턴스를 반환한다.
     *
     * @return {@code available=true} 응답
     */
    public static NicknameAvailabilityResponse ofAvailable() {
        return new NicknameAvailabilityResponse(true);
    }

    /**
     * 사용 불가능한 닉네임 응답 인스턴스를 반환한다.
     *
     * @return {@code available=false} 응답
     */
    public static NicknameAvailabilityResponse ofUnavailable() {
        return new NicknameAvailabilityResponse(false);
    }
}
