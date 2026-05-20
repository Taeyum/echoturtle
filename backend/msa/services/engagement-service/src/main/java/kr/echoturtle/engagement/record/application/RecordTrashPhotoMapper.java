package kr.echoturtle.engagement.record.application;

import kr.echoturtle.engagement.record.application.dto.RecordTrashPhotoCursorResponse.TrashPhotoItem;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

/**
 * 사진 raw 데이터를 {@link TrashPhotoItem} 응답 항목으로 변환하는 매퍼 컴포넌트.
 *
 * <p>engagement read model projection 또는 chat-media internal HTTP 에서 수신한
 * {@link RawPhotoView} 를 소비하여 imageUrl / thumbnailUrl 을 조립한다.</p>
 *
 * <p>imageUrl 은 chat-media-service 의 binary 조회 절대 path 로 고정되며
 * thumbnailUrl 은 thumbnail 인프라 미도입 구간에서 null 을 반환한다 (Phase 1 placeholder).</p>
 *
 * @since 2026-05-12
 */
@Component
@RequiredArgsConstructor
public class RecordTrashPhotoMapper {

    /**
     * {@link RawPhotoView} 를 {@link TrashPhotoItem} 으로 변환한다.
     *
     * <p>imageUrl 은 {@code /api/v1/chat/raids/{raidId}/photos/{photoId}/binary} 형식의
     * 절대 path 로 조립되며, thumbnailUrl 은 Phase 1 에서 항상 null 이다.</p>
     *
     * @param raidId 레이드 ID (imageUrl 경로 조립에 사용)
     * @param raw    chat-media 로부터 수신한 사진 raw 데이터
     * @return imageUrl / thumbnailUrl 이 포함된 사진 응답 항목
     * @since 2026-05-12
     */
    public TrashPhotoItem toItem(final UUID raidId, final RawPhotoView raw) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(raw, "raw must not be null");

        return new TrashPhotoItem(
                raw.photoId(),
                buildImageUrl(raidId, raw.photoId(), raw.objectKey()),
                null,
                raw.objectKey(),
                raw.contentType(),
                raw.visibility(),
                raw.uploadedAt()
        );
    }

    /**
     * 사진 binary 조회 path 를 조립한다.
     *
     * <p>{@code objectKey} 가 절대 URL (http(s)://) 로 시작하면 IoT trash detection 의
     * image_url 같이 외부 absolute URL 로 간주하여 그대로 사용한다.
     * 그 외에는 chat-media-service 의 chat 사진 binary 절대 path 를 조립한다.</p>
     *
     * @param raidId    레이드 ID
     * @param photoId   사진 ID
     * @param objectKey S3 object key 또는 절대 URL
     * @return binary 조회 path 또는 절대 URL
     */
    private String buildImageUrl(final UUID raidId, final String photoId, final String objectKey) {
        if (objectKey != null && (objectKey.startsWith("http://") || objectKey.startsWith("https://"))) {
            return objectKey;
        }
        return "/api/v1/chat/raids/" + raidId + "/photos/" + photoId + "/binary";
    }
}
