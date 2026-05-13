package kr.echoturtle.chatmedia.infrastructure.projection;

import java.util.UUID;

/**
 * engagement 내부 API 에서 조회한 레이드 사진 권한 snapshot.
 *
 * @param hostUserId  레이드 주최자 ID
 * @param participant 참여자 여부
 * @since 2026-05-13
 */
public record EngagementPermissionSnapshot(UUID hostUserId, boolean participant) {
}
