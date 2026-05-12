package kr.echoturtle.chatmedia.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;

/**
 * 사진 presign URL 발급 요청 DTO.
 *
 * <p>클라이언트가 S3 직접 업로드를 위한 presigned URL 을 요청할 때 사용한다.
 * contentType 은 허용된 이미지 MIME 타입만 허용한다.</p>
 *
 * @param contentType 업로드할 파일의 MIME 타입 (image/jpeg, image/png, image/webp)
 * @param visibility  사진 공개 범위 (PUBLIC 또는 RAID_ONLY, 기본값 PUBLIC)
 * @since 2026-05-12
 */
public record PhotoPresignRequest(

        @NotBlank(message = "contentType 은 필수입니다")
        @Pattern(
                regexp = "^image/(jpeg|png|webp)$",
                message = "지원하는 이미지 타입은 image/jpeg, image/png, image/webp 입니다"
        )
        String contentType,

        PhotoVisibility visibility
) {

    /**
     * visibility 가 null 이면 PUBLIC 으로 정규화된 요청을 반환한다.
     *
     * @return visibility 가 결정된 {@link PhotoPresignRequest}
     */
    public PhotoPresignRequest withDefaultVisibility() {
        if (this.visibility == null) {
            return new PhotoPresignRequest(this.contentType, PhotoVisibility.PUBLIC);
        }
        return this;
    }
}
