package kr.echoturtle.monolithicapp.auth.api.dto;

import java.util.UUID;

/**
 * 게스트 자격 흡수(claim) 응답 DTO.
 *
 * @param userId                자격을 흡수한 등록 사용자 ID
 * @param claimedGuestId        흡수된 게스트 세션 ID (이미 claim됐거나 쿠키 없으면 null)
 * @param invalidateGuestSession 게스트 세션 쿠키를 만료시켜야 하는지 여부
 * @since 2026-04-23
 */
public record ClaimResponse(UUID userId, UUID claimedGuestId, boolean invalidateGuestSession) {}
