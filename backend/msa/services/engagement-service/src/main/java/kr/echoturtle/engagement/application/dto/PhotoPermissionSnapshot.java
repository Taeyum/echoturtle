package kr.echoturtle.engagement.application.dto;

import java.util.UUID;

/**
 * 사진 업로드 권한 결정에 필요한 host/participant snapshot.
 *
 * <p>cross-service (chat-media-service) fallback path 에서 사용되며,
 * 응답 DTO 와 동일한 모양이지만 application 계층 경계 안에서만 사용된다.</p>
 *
 * @param hostUserId  레이드 주최자 ID
 * @param participant 요청자의 활성 참여자 여부
 * @since 2026-05-22
 */
public record PhotoPermissionSnapshot(UUID hostUserId, boolean participant) {}
