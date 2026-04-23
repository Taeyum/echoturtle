package kr.echoturtle.monolithicapp.user.dto;

import java.util.UUID;

/**
 * 게스트 사용자 생성 커맨드.
 *
 * <p>Issue 03 (User 도메인)에서 본 구현이 추가된다. 현재는 컴파일 stub이다.</p>
 *
 * @param referralCode 추천 코드 (nullable)
 * @since 2026-04-23
 */
public record GuestProvisionCommand(UUID referralCode) {}
