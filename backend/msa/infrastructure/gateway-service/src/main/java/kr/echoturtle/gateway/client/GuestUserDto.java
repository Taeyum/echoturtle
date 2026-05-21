package kr.echoturtle.gateway.client;

/**
 * User Service의 게스트 사용자 조회 응답 DTO.
 *
 * <p>GET /internal/users/guest/by-guest-id/{guestId} 응답을 매핑한다.
 * {@code id}는 User Service의 내부 userId(UUIDv7)이다.</p>
 *
 * @param id 사용자 내부 ID (UUIDv7 문자열)
 * @since 2026-05-10
 */
public record GuestUserDto(String id) {}
