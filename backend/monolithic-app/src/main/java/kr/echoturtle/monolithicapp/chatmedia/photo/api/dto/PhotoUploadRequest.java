package kr.echoturtle.monolithicapp.chatmedia.photo.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 사진 multipart 업로드 시 동반되는 form field — 공개 범위 등 메타데이터.
 *
 * <p>2026-05 Phase 8-B-2 (S3 presigned → multipart POST 전환) 으로 신설.
 * 이전의 {@code PresignRequest} (contentType + visibility) 중 {@code contentType} 은 본문 magic number
 * 로 서버가 직접 판정하므로 폐기되었고, {@code visibility} 만 남았다.</p>
 *
 * <p>multipart 요청에서는 본 record 가 통째로 JSON body 가 아니라 form field 로 전달된다 —
 * controller 는 {@code @RequestParam("visibility")} 로 직접 받는 방식도 가능하나, validation 일관성
 * 유지를 위해 record 로 묶었다. controller 는 {@code @ModelAttribute} 또는 직접 field 바인딩으로 처리.</p>
 *
 * @param visibility 공개 범위 (PUBLIC 또는 RAID_ONLY)
 * @since 2026-05
 */
public record PhotoUploadRequest(

        @NotBlank
        @Pattern(regexp = "PUBLIC|RAID_ONLY", message = "공개 범위는 PUBLIC 또는 RAID_ONLY 이어야 합니다")
        String visibility
) {
}
