package kr.echoturtle.monolithicapp.chatmedia.photo.api.dto;

import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;

import java.time.Instant;
import java.util.UUID;

/**
 * 사진 단건 응답 DTO.
 *
 * @param id          사진 ID (UUIDv7 문자열, 커서로 활용 가능)
 * @param raidId      레이드 ID
 * @param uploaderId  업로더 사용자 ID
 * @param objectKey   S3 객체 키
 * @param visibility  공개 범위
 * @param contentType 파일 MIME 타입
 * @param uploadedAt  업로드 일시
 * @since 2026-04-23
 */
public record PhotoResponse(
        String id,
        UUID raidId,
        UUID uploaderId,
        String objectKey,
        PhotoVisibility visibility,
        String contentType,
        Instant uploadedAt
) {

    /**
     * {@link Photo} 도메인 객체에서 응답 DTO를 생성한다.
     *
     * @param photo 사진 도메인 객체
     * @return 응답 DTO
     * @since 2026-04-23
     */
    public static PhotoResponse from(final Photo photo) {
        return new PhotoResponse(
                photo.getId(),
                photo.getRaidId(),
                photo.getUploaderId(),
                photo.getObjectKey(),
                photo.getVisibility(),
                photo.getContentType(),
                photo.getUploadedAt()
        );
    }
}
