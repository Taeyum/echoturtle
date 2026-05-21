package kr.echoturtle.monolithicapp.auth.application;

import java.util.UUID;

/**
 * 게스트 생성 결과를 담는 record.
 *
 * @param userId      생성된 사용자 ID
 * @param guestId     게스트 세션 ID
 * @param cookieValue 발급된 GUEST_SESSION 쿠키 값
 * @since 2026-04-23
 */
public record CreatedGuest(UUID userId, UUID guestId, String cookieValue) {}
