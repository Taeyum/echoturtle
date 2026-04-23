package kr.echoturtle.monolithicapp.user.dto;

import java.util.UUID;

/**
 * 게스트 사용자 생성 커맨드 DTO.
 *
 * <p>guestIdHint가 null이면 서버가 UUIDv7로 새 guestId를 발급한다.
 * 클라이언트가 이전에 발급받은 guestId를 전달하면 멱등성 보장에 활용할 수 있다.</p>
 *
 * @param guestIdHint 클라이언트가 제안하는 guestId (null이면 서버 발급)
 * @since 2026-04-23
 */
public record GuestProvisionCommand(UUID guestIdHint) {}
