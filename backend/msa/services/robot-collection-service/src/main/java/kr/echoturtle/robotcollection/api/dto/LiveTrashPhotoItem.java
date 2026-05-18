package kr.echoturtle.robotcollection.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 레이드 실시간 쓰레기 검출 사진 단건 항목.
 *
 * <p>engagement-service 의 internal endpoint 응답 및 native query 결과 변환에 사용된다.</p>
 *
 * @param detectionId 검출 ID
 * @param classId     IoT vision 클래스 번호
 * @param className   IoT vision 클래스 식별명
 * @param imageUrl    캡처 이미지 URL
 * @param observedAt  센서 관측 일시
 * @since 2026-05-18
 */
public record LiveTrashPhotoItem(
        UUID detectionId,
        int classId,
        String className,
        String imageUrl,
        OffsetDateTime observedAt
) {
}
