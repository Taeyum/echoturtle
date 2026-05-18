package kr.echoturtle.robotcollection.api.dto;

import java.util.List;
import java.util.UUID;

/**
 * 레이드 실시간 쓰레기 사진 목록 internal API 응답.
 *
 * <p>engagement-service 의 cross-service 호출
 * {@code GET /internal/raids/{raidId}/trash-photos?classId={classId}&size={size}} 에 대한 응답 구조다.</p>
 *
 * @param raidId  레이드 ID
 * @param classId IoT vision 클래스 번호
 * @param photos  검출 이미지 항목 목록
 * @since 2026-05-18
 */
public record LiveTrashPhotosInternalResponse(
        UUID raidId,
        int classId,
        List<LiveTrashPhotoItem> photos
) {
}
