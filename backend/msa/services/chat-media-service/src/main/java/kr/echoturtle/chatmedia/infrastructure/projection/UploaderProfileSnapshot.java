package kr.echoturtle.chatmedia.infrastructure.projection;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * 업로더 프로필 snapshot.
 *
 * @param userId          사용자 ID
 * @param nickname        닉네임
 * @param profileImageUrl 프로필 이미지 URL
 * @param version         프로필 이벤트 버전
 * @since 2026-05-13
 */
public record UploaderProfileSnapshot(
        UUID userId,
        String nickname,
        @Nullable String profileImageUrl,
        long version
) {
}
