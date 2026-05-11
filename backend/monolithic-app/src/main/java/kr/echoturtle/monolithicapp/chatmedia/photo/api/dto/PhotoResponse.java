package kr.echoturtle.monolithicapp.chatmedia.photo.api.dto;

import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * 사진 단건 외부 응답 DTO.
 *
 * <p>클라이언트에 노출되는 API 계약을 정의한다.
 * {@code uploadedAt}은 UTC offset({@code +00:00})을 포함한 {@link OffsetDateTime}으로 직렬화된다.
 * {@code photoId}는 {@link UUID} 타입으로 노출하여 후속 binary 요청에 활용 가능하다.</p>
 *
 * @param photoId    사진 ID
 * @param imageUrl   사진 접근 URL (백엔드 binary 릴레이 엔드포인트)
 * @param visibility 공개 범위
 * @param uploadedAt 업로드 일시 (UTC)
 * @param uploaderNickname 업로더 닉네임
 * @param uploaderProfileImageUrl 업로더 프로필 이미지 URL
 * @param canDelete 현재 요청자의 삭제 가능 여부
 * @since 2026-04-26
 */
public record PhotoResponse(
        UUID photoId,
        String imageUrl,
        PhotoVisibility visibility,
        OffsetDateTime uploadedAt,
        String uploaderNickname,
        String uploaderProfileImageUrl,
        boolean canDelete
) {

    /**
     * {@link Photo} 도메인 객체와 조립된 이미지 URL로 응답 DTO를 생성한다.
     *
     * @param photo    사진 도메인 객체
     * @param imageUrl 조립된 사진 접근 URL
     * @param uploader 업로더 사용자 정보
     * @param canDelete 현재 요청자의 삭제 가능 여부
     * @return 외부 응답 DTO
     * @since 2026-04-26
     */
    public static PhotoResponse from(
            final Photo photo,
            final String imageUrl,
            final UserResponse uploader,
            final boolean canDelete
    ) {
        return new PhotoResponse(
                UUID.fromString(photo.getId()),
                imageUrl,
                photo.getVisibility(),
                OffsetDateTime.ofInstant(photo.getUploadedAt(), ZoneOffset.UTC),
                resolveNickname(uploader),
                uploader != null ? uploader.profileImageUrl() : null,
                canDelete
        );
    }

    private static String resolveNickname(final UserResponse uploader) {
        if (uploader == null || uploader.nickname() == null || uploader.nickname().isBlank()) {
            return "알 수 없음";
        }

        return uploader.nickname();
    }
}
