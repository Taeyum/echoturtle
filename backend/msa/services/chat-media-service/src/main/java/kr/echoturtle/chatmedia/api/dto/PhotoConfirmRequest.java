package kr.echoturtle.chatmedia.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import kr.echoturtle.chatmedia.domain.TrashType;

/**
 * 사진 confirm 요청 DTO.
 *
 * <p>클라이언트가 S3 업로드 완료 후 사진을 확정할 때 사용한다.
 * objectKey 는 presign 발급 시 서버가 반환한 S3 객체 키와 일치해야 한다.
 * trashType 은 9종 TrashType enum 중 하나여야 하며, monolith canonical contract 을 따른다.</p>
 *
 * @param objectKey S3 객체 키 (presign 응답의 objectKey 와 일치해야 함)
 * @param trashType 사진에 찍힌 쓰레기 종류
 * @since 2026-05-12
 */
public record PhotoConfirmRequest(

        @NotBlank(message = "objectKey 는 필수입니다")
        String objectKey,

        @NotNull(message = "trashType 은 필수입니다")
        TrashType trashType
) {
}
