package kr.echoturtle.monolithicapp.chatmedia.photo.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 일반 레이드 사진 업로드 확정 요청 DTO.
 *
 * <p>참여자들이 함께 찍은 일반 활동 사진(에코 플로깅 등) 의 업로드 확정에 사용한다.
 * {@code objectKey} 는 presign 단계에서 서버가 발급한 키와 정확히 일치해야 한다.
 * 불일치 시 {@code CHAT_008} 에러를 반환한다.</p>
 *
 * <p>본 요청은 {@code photos.confirmed=true} 만 처리하며 쓰레기 종류별 link({@code trash_photos}) 는 생성하지 않는다.
 * 쓰레기 증빙 사진은 IoT/수거 이벤트 writer path 에서 별도로 처리한다.</p>
 *
 * @param objectKey presign 응답에서 수신한 S3 객체 키
 * @since 2026-05-11
 */
public record ConfirmPhotoRequest(

        @NotBlank
        String objectKey
) {
}
