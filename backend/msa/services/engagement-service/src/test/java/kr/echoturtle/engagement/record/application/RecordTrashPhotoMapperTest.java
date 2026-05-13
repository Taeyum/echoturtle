package kr.echoturtle.engagement.record.application;

import kr.echoturtle.engagement.record.application.dto.RecordTrashPhotoCursorResponse.TrashPhotoItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

/**
 * RecordTrashPhotoMapper 단위 테스트.
 *
 * <p>imageUrl 절대 path 형식, thumbnailUrl null 보장, 다양한 raidId/photoId 조합에서의
 * path 조립 정확성을 검증한다.</p>
 */
@DisplayName("RecordTrashPhotoMapper 단위 테스트")
class RecordTrashPhotoMapperTest {

    private final RecordTrashPhotoMapper mapper = new RecordTrashPhotoMapper();

    private static final UUID RAID_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String PHOTO_ID = "01900000-0000-7000-8000-000000000001";

    private RawPhotoView sampleRaw(final String photoId) {
        return new RawPhotoView(
                photoId,
                "raid/" + RAID_ID + "/" + photoId + ".jpg",
                "image/jpeg",
                "PUBLIC",
                Instant.parse("2026-05-12T10:00:00Z")
        );
    }

    @Nested
    @DisplayName("Happy Path — imageUrl 정상 조립")
    class HappyPath {

        @Test
        @DisplayName("imageUrl 이 /api/v1/chat/raids/{raidId}/photos/{photoId}/binary 형식이다")
        void imageUrl_형식_검증() {
            final RawPhotoView raw = sampleRaw(PHOTO_ID);

            final TrashPhotoItem item = mapper.toItem(RAID_ID, raw);

            final String expectedUrl = "/api/v1/chat/raids/" + RAID_ID + "/photos/" + PHOTO_ID + "/binary";
            assertThat(item.imageUrl()).isEqualTo(expectedUrl);
        }

        @Test
        @DisplayName("raw 의 나머지 필드가 1:1 로 매핑된다")
        void 나머지_필드_1대1_매핑() {
            final RawPhotoView raw = sampleRaw(PHOTO_ID);

            final TrashPhotoItem item = mapper.toItem(RAID_ID, raw);

            assertThat(item.photoId()).isEqualTo(PHOTO_ID);
            assertThat(item.objectKey()).isEqualTo(raw.objectKey());
            assertThat(item.contentType()).isEqualTo(raw.contentType());
            assertThat(item.visibility()).isEqualTo(raw.visibility());
            assertThat(item.uploadedAt()).isEqualTo(raw.uploadedAt());
        }
    }

    @Nested
    @DisplayName("Edge Case — thumbnailUrl null + 다양한 UUID 조합")
    class EdgeCase {

        @Test
        @DisplayName("thumbnailUrl 은 Phase 1 에서 항상 null 이다")
        void thumbnailUrl_항상_null() {
            final TrashPhotoItem item = mapper.toItem(RAID_ID, sampleRaw(PHOTO_ID));

            assertThat(item.thumbnailUrl()).isNull();
        }

        @Test
        @DisplayName("raidId 가 다른 경우에도 imageUrl 에 정확히 반영된다")
        void 다른_raidId_imageUrl_반영() {
            final UUID anotherRaidId = UUID.fromString("22222222-2222-2222-2222-222222222222");
            final String anotherPhotoId = "01900000-0000-7000-8000-000000000099";

            final TrashPhotoItem item = mapper.toItem(anotherRaidId, sampleRaw(anotherPhotoId));

            assertThat(item.imageUrl())
                    .isEqualTo("/api/v1/chat/raids/" + anotherRaidId + "/photos/" + anotherPhotoId + "/binary");
        }

        @Test
        @DisplayName("photoId 가 다른 경우에도 imageUrl 의 photoId 세그먼트가 정확하다")
        void 다른_photoId_imageUrl_반영() {
            final String differentPhotoId = "ffffffff-ffff-7fff-bfff-ffffffffffff";

            final TrashPhotoItem item = mapper.toItem(RAID_ID, sampleRaw(differentPhotoId));

            assertThat(item.imageUrl()).contains("/photos/" + differentPhotoId + "/binary");
            assertThat(item.imageUrl()).startsWith("/api/v1/chat/raids/" + RAID_ID);
        }
    }

    @Nested
    @DisplayName("Negative — null 파라미터 거부")
    class NegativeCase {

        @Test
        @DisplayName("raidId 가 null 이면 NullPointerException 을 던진다")
        void raidId_null_거부() {
            assertThatNullPointerException()
                    .isThrownBy(() -> mapper.toItem(null, sampleRaw(PHOTO_ID)))
                    .withMessageContaining("raidId");
        }

        @Test
        @DisplayName("raw 가 null 이면 NullPointerException 을 던진다")
        void raw_null_거부() {
            assertThatNullPointerException()
                    .isThrownBy(() -> mapper.toItem(RAID_ID, null))
                    .withMessageContaining("raw");
        }
    }
}
