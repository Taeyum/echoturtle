package kr.echoturtle.auth.api.dto;

/**
 * 게스트 자격 흡수 요청 DTO.
 *
 * <p>요청 바디에 추가 파라미터가 없더라도 향후 확장을 위해 별도 record로 유지한다.
 * 실제 claim 트리거는 USER JWT + GUEST_SESSION 쿠키 존재 여부로만 결정된다.</p>
 *
 * @since 2026-05-19
 */
public record GuestClaimRequest() {
}
