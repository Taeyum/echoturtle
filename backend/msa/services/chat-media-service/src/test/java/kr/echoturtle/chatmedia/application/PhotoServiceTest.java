package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

/**
 * PhotoService 단위 테스트.
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-12
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("PhotoService")
class PhotoServiceTest {

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @InjectMocks
    private PhotoService photoService;

    // ─────────────────────────────────────────────
    // listPhotos
    // ─────────────────────────────────────────────

    @Nested
    @DisplayName("listPhotos — 사진 목록 조회")
    class ListPhotos {

        @Test
        @DisplayName("RAID_ONLY 권한 있음 + 첫 페이지: 전체 사진 반환")
        void canReadRaidOnly_firstPage_returnsAllPhotos() {
            final UUID raidId = UUID.randomUUID();
            final List<Photo> expected = List.of(createPhoto("id1", raidId));
            final PageRequest pageable = PageRequest.ofSize(21);
            given(photoRepository.findByRaidIdAndConfirmedOrderByIdDesc(raidId, true, pageable))
                    .willReturn(expected);

            final List<Photo> result = photoService.listPhotos(raidId, true, null, 21);

            assertThat(result).isEqualTo(expected);
            then(photoRepository).should().findByRaidIdAndConfirmedOrderByIdDesc(raidId, true, pageable);
        }

        @Test
        @DisplayName("RAID_ONLY 권한 있음 + cursor 있음: cursor 이전 사진 반환")
        void canReadRaidOnly_withCursor_returnsCursorPage() {
            final UUID raidId = UUID.randomUUID();
            final String cursor = "cursor-id";
            final List<Photo> expected = List.of(createPhoto("id2", raidId));
            final PageRequest pageable = PageRequest.ofSize(11);
            given(photoRepository.findByRaidIdAndConfirmedAndIdLessThanOrderByIdDesc(raidId, true, cursor, pageable))
                    .willReturn(expected);

            final List<Photo> result = photoService.listPhotos(raidId, true, cursor, 11);

            assertThat(result).isEqualTo(expected);
        }

        @Test
        @DisplayName("RAID_ONLY 권한 없음 + 첫 페이지: PUBLIC 사진만 반환")
        void cannotReadRaidOnly_firstPage_returnsPublicOnly() {
            final UUID raidId = UUID.randomUUID();
            final List<Photo> expected = Collections.emptyList();
            final PageRequest pageable = PageRequest.ofSize(21);
            given(photoRepository.findByRaidIdAndConfirmedAndVisibilityOrderByIdDesc(
                    raidId, true, PhotoVisibility.PUBLIC, pageable)).willReturn(expected);

            final List<Photo> result = photoService.listPhotos(raidId, false, null, 21);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("RAID_ONLY 권한 없음 + cursor 있음: PUBLIC 사진 cursor 이후 반환")
        void cannotReadRaidOnly_withCursor_returnsPublicCursorPage() {
            final UUID raidId = UUID.randomUUID();
            final String cursor = "cursor-id";
            final PageRequest pageable = PageRequest.ofSize(21);
            given(photoRepository.findByRaidIdAndConfirmedAndVisibilityAndIdLessThanOrderByIdDesc(
                    raidId, true, PhotoVisibility.PUBLIC, cursor, pageable)).willReturn(List.of());

            final List<Photo> result = photoService.listPhotos(raidId, false, cursor, 21);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("raidId 가 null 이면 NullPointerException 발생")
        void nullRaidId_throwsNPE() {
            assertThatThrownBy(() -> photoService.listPhotos(null, true, null, 21))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ─────────────────────────────────────────────
    // hasRaidOnlyPhoto
    // ─────────────────────────────────────────────

    @Nested
    @DisplayName("hasRaidOnlyPhoto — RAID_ONLY 사진 존재 여부")
    class HasRaidOnlyPhoto {

        @Test
        @DisplayName("RAID_ONLY 확정 사진 존재: true 반환")
        void raidOnlyPhotoExists_returnsTrue() {
            final UUID raidId = UUID.randomUUID();
            given(photoRepository.existsByRaidIdAndConfirmedAndVisibility(raidId, true, PhotoVisibility.RAID_ONLY))
                    .willReturn(true);

            assertThat(photoService.hasRaidOnlyPhoto(raidId)).isTrue();
        }

        @Test
        @DisplayName("RAID_ONLY 확정 사진 없음: false 반환")
        void noRaidOnlyPhoto_returnsFalse() {
            final UUID raidId = UUID.randomUUID();
            given(photoRepository.existsByRaidIdAndConfirmedAndVisibility(raidId, true, PhotoVisibility.RAID_ONLY))
                    .willReturn(false);

            assertThat(photoService.hasRaidOnlyPhoto(raidId)).isFalse();
        }

        @Test
        @DisplayName("raidId 가 null 이면 NullPointerException 발생")
        void nullRaidId_throwsNPE() {
            assertThatThrownBy(() -> photoService.hasRaidOnlyPhoto(null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ─────────────────────────────────────────────
    // confirmPhoto
    // ─────────────────────────────────────────────

    @Nested
    @DisplayName("confirmPhoto — 사진 확정")
    class ConfirmPhoto {

        @Test
        @DisplayName("Happy: photoId 일치 + pending photo — confirmed=true 저장 후 반환")
        void confirm_matchingPhotoId_returnsConfirmedPhoto() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPhotoWithId(photoId.toString(), raidId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));
            given(photoRepository.save(photo)).willReturn(photo);

            final Photo result = photoService.confirmPhoto(raidId, photoId, uploaderId, objectKey);

            assertThat(result.isConfirmed()).isTrue();
            then(photoRepository).should().save(photo);
        }

        @Test
        @DisplayName("Edge: 이미 confirmed — 저장 없이 현재 상태 반환 (멱등)")
        void confirm_alreadyConfirmed_idempotentReturn() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createConfirmedPhoto(photoId.toString(), raidId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));

            final Photo result = photoService.confirmPhoto(raidId, photoId, uploaderId, objectKey);

            assertThat(result.isConfirmed()).isTrue();
            then(photoRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("Negative: objectKey 불일치 — PHOTO_CONFIRM_NOT_FOUND 예외")
        void confirm_objectKeyMismatch_throwsConfirmNotFound() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, "wrong-key"))
                    .willReturn(Optional.empty());

            assertThatThrownBy(() -> photoService.confirmPhoto(raidId, photoId, uploaderId, "wrong-key"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND));
        }

        @Test
        @DisplayName("Negative: 삭제 요청된 photo — PHOTO_CONFIRM_NOT_FOUND 예외")
        void confirm_deleteRequestedPhoto_throwsConfirmNotFound() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPhotoWithId(photoId.toString(), raidId);
            photo.markDeleteRequested(uploaderId, Instant.now());

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));

            assertThatThrownBy(() -> photoService.confirmPhoto(raidId, photoId, uploaderId, objectKey))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND));
            then(photoRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("Negative: photoId 불일치 — PHOTO_ID_MISMATCH 예외")
        void confirm_photoIdMismatch_throwsIdMismatch() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID wrongPhotoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPhotoWithId("actual-id", raidId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));

            assertThatThrownBy(() -> photoService.confirmPhoto(raidId, wrongPhotoId, uploaderId, objectKey))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_ID_MISMATCH));
        }

        @Test
        @DisplayName("Negative: raidId null — NullPointerException 발생")
        void confirm_nullRaidId_throwsNPE() {
            assertThatThrownBy(() -> photoService.confirmPhoto(null, UUID.randomUUID(), UUID.randomUUID(), "key"))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ─────────────────────────────────────────────
    // savePending
    // ─────────────────────────────────────────────

    @Nested
    @DisplayName("savePending — pending 사진 생성")
    class SavePending {

        @Test
        @DisplayName("Happy: 정상 파라미터 — UUIDv7 ID 발급 + Photo 저장")
        void savePending_validParams_savesPhoto() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID newId = UUID.randomUUID();
            final Photo photo = createPhotoWithId(newId.toString(), raidId);

            given(uuidV7Generator.next()).willReturn(newId);
            given(photoRepository.save(any(Photo.class))).willReturn(photo);

            final Photo result = photoService.savePending(
                    raidId, uploaderId, "object-key", PhotoVisibility.PUBLIC, "image/jpeg");

            assertThat(result).isNotNull();
            then(photoRepository).should(times(1)).save(any(Photo.class));
        }

        @Test
        @DisplayName("Negative: raidId null — NullPointerException")
        void savePending_nullRaidId_throwsNPE() {
            assertThatThrownBy(() -> photoService.savePending(
                    null, UUID.randomUUID(), "key", PhotoVisibility.PUBLIC, "image/jpeg"))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: contentType null — NullPointerException")
        void savePending_nullContentType_throwsNPE() {
            assertThatThrownBy(() -> photoService.savePending(
                    UUID.randomUUID(), UUID.randomUUID(), "key", PhotoVisibility.PUBLIC, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ─────────────────────────────────────────────
    // test fixtures
    // ─────────────────────────────────────────────

    private Photo createPhoto(final String id, final UUID raidId) {
        return Photo.builder()
                .id(id)
                .raidId(raidId)
                .uploaderId(UUID.randomUUID())
                .objectKey("key")
                .visibility(PhotoVisibility.PUBLIC)
                .fileSize(0L)
                .contentType("image/jpeg")
                .uploadedAt(Instant.now())
                .confirmed(false)
                .build();
    }

    private Photo createPhotoWithId(final String id, final UUID raidId) {
        return Photo.builder()
                .id(id)
                .raidId(raidId)
                .uploaderId(UUID.randomUUID())
                .objectKey("key")
                .visibility(PhotoVisibility.PUBLIC)
                .fileSize(0L)
                .contentType("image/jpeg")
                .uploadedAt(Instant.now())
                .confirmed(false)
                .build();
    }

    private Photo createConfirmedPhoto(final String id, final UUID raidId) {
        final Photo photo = Photo.builder()
                .id(id)
                .raidId(raidId)
                .uploaderId(UUID.randomUUID())
                .objectKey("key")
                .visibility(PhotoVisibility.PUBLIC)
                .fileSize(0L)
                .contentType("image/jpeg")
                .uploadedAt(Instant.now())
                .confirmed(false)
                .build();
        photo.confirm();
        return photo;
    }
}
