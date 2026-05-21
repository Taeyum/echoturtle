package kr.echoturtle.engagement.api.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 실시간 쓰레기 검출 사진 목록 API 응답.
 *
 * <p>monolithic-app {@code RaidLiveTrashPhotosResponse} 와 동일한 필드 구조를 유지한다.</p>
 *
 * @param raidId  레이드 ID
 * @param classId IoT vision 클래스 번호
 * @param photos  검출 이미지 항목 목록
 * @since 2026-05-18
 */
public record RaidLiveTrashPhotosResponse(
        UUID raidId,
        int classId,
        List<DetectionPhotoItem> photos
) {

    /**
     * 검출 이미지 단건 항목.
     *
     * @param detectionId 검출 ID
     * @param classId     IoT vision 클래스 번호
     * @param className   IoT vision 클래스 식별명
     * @param imageUrl    캡처 이미지 URL
     * @param observedAt  센서 관측 일시
     * @since 2026-05-18
     */
    public record DetectionPhotoItem(
            UUID detectionId,
            int classId,
            String className,
            String imageUrl,
            OffsetDateTime observedAt
    ) {
    }
}
