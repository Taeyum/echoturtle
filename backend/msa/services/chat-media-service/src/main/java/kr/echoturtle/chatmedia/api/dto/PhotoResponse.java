package kr.echoturtle.chatmedia.api.dto;

import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.infrastructure.projection.UploaderProfileSnapshot;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

/**
 * 사진 단건 응답 DTO.
 *
 * <p>frontend 의 사진 응답 contract 와 동일하게 업로더 프로필 및 삭제 가능 여부를 포함한다.</p>
 *
 * <p>imageUrl 은 binary 스트림 endpoint 의 절대 경로
 * {@code /api/v1/chat/raids/{raidId}/photos/{photoId}/binary} 를 사용한다.</p>
 *
 * @param photoId                 사진 ID (Photo._id, UUIDv7 문자열)
 * @param imageUrl                binary 스트림 endpoint 경로
 * @param visibility              사진 공개 범위
 * @param uploadedAt              업로드 시각 (UTC Instant)
 * @param uploaderNickname        업로더 닉네임
 * @param uploaderProfileImageUrl 업로더 프로필 이미지 URL
 * @param canDelete               요청자가 삭제할 수 있으면 true
 * @since 2026-05-12
 */
public record PhotoResponse(
        String photoId,
        String imageUrl,
        PhotoVisibility visibility,
        Instant uploadedAt,
        String uploaderNickname,
        @Nullable String uploaderProfileImageUrl,
        boolean canDelete
) {

    /**
     * Photo 도메인 객체로부터 PhotoResponse 를 생성한다.
     *
     * <p>imageUrl 은 {@code /api/v1/chat/raids/{raidId}/photos/{photoId}/binary} 형식으로 구성된다.</p>
     *
     * @param raidId 사진이 속한 레이드 ID
     * @param photo  Photo 도메인 객체
     * @return 변환된 {@link PhotoResponse}
     */
    public static PhotoResponse from(final UUID raidId, final Photo photo) {
        return from(
                raidId,
                photo,
                new UploaderProfileSnapshot(photo.getUploaderId(), "알 수 없음", null, 0L),
                false
        );
    }

    /**
     * Photo 도메인 객체와 업로더 프로필로부터 PhotoResponse 를 생성한다.
     *
     * @param raidId     사진이 속한 레이드 ID
     * @param photo      Photo 도메인 객체
     * @param uploader   업로더 프로필 snapshot
     * @param canDelete  삭제 가능 여부
     * @return 변환된 {@link PhotoResponse}
     * @since 2026-05-13
     */
    public static PhotoResponse from(
            final UUID raidId,
            final Photo photo,
            final UploaderProfileSnapshot uploader,
            final boolean canDelete
    ) {
        final String imageUrl = "/api/v1/chat/raids/" + raidId + "/photos/" + photo.getId() + "/binary";
        return new PhotoResponse(
                photo.getId(),
                imageUrl,
                photo.getVisibility(),
                photo.getUploadedAt(),
                uploader.nickname(),
                uploader.profileImageUrl(),
                canDelete
        );
    }
}
