package kr.echoturtle.monolithicapp.chatmedia.photo.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;

/**
 * 사진 업로드 확정 요청 DTO.
 *
 * <p>{@code objectKey}는 presign 단계에서 서버가 발급한 키와 정확히 일치해야 한다.
 * 불일치 시 {@code CHAT_008} 에러를 반환한다.</p>
 *
 * <p>{@code trashType}는 시민이 confirm 시점에 입력하는 쓰레기 종류이며,
 * 사진을 종류별 link 컬렉션({@code trash_photos})에 적재하는 데 사용한다.</p>
 *
 * @param objectKey presign 응답에서 수신한 S3 객체 키
 * @param trashType 사용자가 선택한 쓰레기 종류 (9종 중 하나, 필수)
 * @since 2026-04-23
 */
public record ConfirmRequest(

        @NotBlank
        String objectKey,

        @NotNull
        TrashReportType trashType
) {
}
