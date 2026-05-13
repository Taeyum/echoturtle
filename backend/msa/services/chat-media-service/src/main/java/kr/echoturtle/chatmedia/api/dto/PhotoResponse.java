package kr.echoturtle.chatmedia.api.dto;

import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;

import java.time.Instant;
import java.util.UUID;

/**
 * 사진 단건 응답 DTO.
 *
 * <p>기본 4 필드 (photoId, imageUrl, visibility, uploadedAt) 만 포함한다.
 * uploaderNickname / uploaderProfileImageUrl / canDelete 3 필드는 MR-4 followup 에서 추가된다.</p>
 *
 * <p>imageUrl 은 binary 스트림 endpoint 의 절대 경로
 * {@code /api/v1/chat/raids/{raidId}/photos/{photoId}/binary} 를 사용한다.</p>
 *
 * @param photoId    사진 ID (Photo._id, UUIDv7 문자열)
 * @param imageUrl   binary 스트림 endpoint 경로
 * @param visibility 사진 공개 범위
 * @param uploadedAt 업로드 시각 (UTC Instant)
 * @since 2026-05-12
 */
public record PhotoResponse(
        String photoId,
        String imageUrl,
        PhotoVisibility visibility,
        Instant uploadedAt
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
        final String imageUrl = "/api/v1/chat/raids/" + raidId + "/photos/" + photo.getId() + "/binary";
        return new PhotoResponse(
                photo.getId(),
                imageUrl,
                photo.getVisibility(),
                photo.getUploadedAt()
        );
    }
}
