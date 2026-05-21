package kr.echoturtle.monolithicapp.chatmedia.photo.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 사진 업로드 Presigned URL 발급 요청 DTO.
 *
 * @param contentType 업로드할 파일의 MIME 타입 (image/jpeg, image/png, image/webp, image/heic, image/heif 허용)
 * @param visibility  공개 범위 (PUBLIC 또는 RAID_ONLY)
 * @since 2026-04-23
 */
public record PresignRequest(

        @NotBlank
        @Pattern(regexp = "image/(jpeg|png|webp|heic|heif)", message = "지원하지 않는 파일 형식입니다 (jpeg/png/webp/heic/heif만 허용)")
        String contentType,

        @NotBlank
        @Pattern(regexp = "PUBLIC|RAID_ONLY", message = "공개 범위는 PUBLIC 또는 RAID_ONLY 이어야 합니다")
        String visibility
) {
}
