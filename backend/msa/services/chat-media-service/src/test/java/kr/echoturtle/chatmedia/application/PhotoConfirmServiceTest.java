package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.domain.TrashPhoto;
import kr.echoturtle.chatmedia.domain.TrashType;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.kafka.ChatMediaEventPublisher;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.chatmedia.infrastructure.persistence.TrashPhotoRepository;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

/**
 * PhotoConfirmService 단위 테스트.
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-12
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("PhotoConfirmService")
class PhotoConfirmServiceTest {

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private TrashPhotoRepository trashPhotoRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private ChatMediaEventPublisher eventPublisher;

    @InjectMocks
    private PhotoConfirmService photoConfirmService;

    // ─────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────

    @Nested
    @DisplayName("정상 confirm 시나리오")
    class HappyPath {

        @Test
        @DisplayName("pending photo confirm 성공: Photo.confirmed=true + TrashPhoto link 저장")
        void confirm_pendingPhoto_savesConfirmedAndLink() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final UUID linkId = UUID.randomUUID();
            final Photo photo = createPendingPhoto(photoId.toString(), raidId, uploaderId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));
            given(photoRepository.save(photo)).willReturn(photo);
            given(uuidV7Generator.next()).willReturn(linkId);
            given(trashPhotoRepository.save(any(TrashPhoto.class))).willReturn(null);

            final Photo result = photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, TrashType.CAN);

            assertThat(result.isConfirmed()).isTrue();
            then(photoRepository).should(times(1)).save(photo);
            then(trashPhotoRepository).should(times(1)).save(any(TrashPhoto.class));
            then(eventPublisher).should(times(1)).publishPhotoConfirmed(photo, TrashType.CAN);
        }

        @Test
        @DisplayName("pending photo confirm 후 trashType 이 요청값과 일치")
        void confirm_pendingPhoto_trashTypeSaved() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPendingPhoto(photoId.toString(), raidId, uploaderId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));
            given(photoRepository.save(photo)).willReturn(photo);
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID());
            given(trashPhotoRepository.save(any(TrashPhoto.class))).willAnswer(inv -> {
                final TrashPhoto link = inv.getArgument(0);
                assertThat(link.getTrashType()).isEqualTo(TrashType.CIGARETTE);
                return link;
            });

            photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, TrashType.CIGARETTE);
        }
    }

    // ─────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────

    @Nested
    @DisplayName("경계 케이스")
    class EdgeCase {

        @Test
        @DisplayName("이미 confirmed + 같은 trashType 으로 재확정: 추가 link/Photo 저장 없음 (멱등)")
        void confirm_alreadyConfirmedSameTrashType_idempotent() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createConfirmedPhoto(photoId.toString(), raidId, uploaderId);
            final TrashPhoto existingLink = createTrashPhoto(raidId, photoId.toString(), TrashType.CAN);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));
            given(trashPhotoRepository.findByRaidIdAndPhotoId(raidId, photoId.toString()))
                    .willReturn(Optional.of(existingLink));

            final Photo result = photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, TrashType.CAN);

            assertThat(result.isConfirmed()).isTrue();
            then(photoRepository).should(never()).save(any());
            then(trashPhotoRepository).should(never()).save(any());
            then(eventPublisher).should(never()).publishPhotoConfirmed(any(), any());
        }

        @Test
        @DisplayName("concurrent confirm 시 DuplicateKeyException: 멱등 처리 — 예외 없이 Photo 반환")
        void confirm_concurrentDuplicate_idempotentOnDuplicateKey() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPendingPhoto(photoId.toString(), raidId, uploaderId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));
            given(photoRepository.save(photo)).willReturn(photo);
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID());
            willThrow(new DuplicateKeyException("uniq_raid_photo"))
                    .given(trashPhotoRepository).save(any(TrashPhoto.class));
            given(trashPhotoRepository.findByRaidIdAndPhotoId(raidId, photoId.toString()))
                    .willReturn(Optional.of(createTrashPhoto(raidId, photoId.toString(), TrashType.PLASTIC_BAG)));

            final Photo result = photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, TrashType.PLASTIC_BAG);

            assertThat(result.isConfirmed()).isTrue();
        }

        @Test
        @DisplayName("이미 confirmed 이나 link 없음: link 재생성 후 Photo 반환")
        void confirm_confirmedWithoutLink_recreatesLink() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createConfirmedPhoto(photoId.toString(), raidId, uploaderId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));
            given(trashPhotoRepository.findByRaidIdAndPhotoId(raidId, photoId.toString()))
                    .willReturn(Optional.empty());
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID());
            given(trashPhotoRepository.save(any(TrashPhoto.class))).willReturn(null);

            final Photo result = photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, TrashType.PAPER);

            assertThat(result.isConfirmed()).isTrue();
            then(trashPhotoRepository).should(times(1)).save(any(TrashPhoto.class));
        }
    }

    // ─────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────

    @Nested
    @DisplayName("실패 케이스")
    class NegativeCase {

        @Test
        @DisplayName("이미 confirmed + 다른 trashType: PHOTO_CONFIRM_TRASH_TYPE_CONFLICT 예외")
        void confirm_confirmedDifferentTrashType_throwsConflict() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createConfirmedPhoto(photoId.toString(), raidId, uploaderId);
            final TrashPhoto existingLink = createTrashPhoto(raidId, photoId.toString(), TrashType.CAN);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));
            given(trashPhotoRepository.findByRaidIdAndPhotoId(raidId, photoId.toString()))
                    .willReturn(Optional.of(existingLink));

            assertThatThrownBy(() ->
                    photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, TrashType.CIGARETTE))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_TRASH_TYPE_CONFLICT));
        }

        @Test
        @DisplayName("concurrent confirm 중 다른 trashType 으로 unique 충돌: PHOTO_CONFIRM_TRASH_TYPE_CONFLICT 예외")
        void confirm_concurrentDuplicateDifferentTrashType_throwsConflict() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPendingPhoto(photoId.toString(), raidId, uploaderId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));
            given(photoRepository.save(photo)).willReturn(photo);
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID());
            willThrow(new DuplicateKeyException("uniq_raid_photo"))
                    .given(trashPhotoRepository).save(any(TrashPhoto.class));
            given(trashPhotoRepository.findByRaidIdAndPhotoId(raidId, photoId.toString()))
                    .willReturn(Optional.of(createTrashPhoto(raidId, photoId.toString(), TrashType.CAN)));

            assertThatThrownBy(() ->
                    photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, TrashType.CIGARETTE))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_TRASH_TYPE_CONFLICT));
        }

        @Test
        @DisplayName("trashType null: IllegalArgumentException 발생")
        void confirm_nullTrashType_throwsIllegalArgument() {
            final UUID raidId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();

            assertThatThrownBy(() ->
                    photoConfirmService.confirm(raidId, photoId, uploaderId, "key", null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("trashType");
        }

        @Test
        @DisplayName("objectKey 불일치 — PHOTO_CONFIRM_NOT_FOUND 예외")
        void confirm_objectKeyMismatch_throwsNotFound() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, "wrong-key"))
                    .willReturn(Optional.empty());

            assertThatThrownBy(() ->
                    photoConfirmService.confirm(raidId, UUID.randomUUID(), uploaderId, "wrong-key", TrashType.CAN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND));
        }

        @Test
        @DisplayName("삭제 요청된 photo confirm — PHOTO_CONFIRM_NOT_FOUND 예외")
        void confirm_deleteRequestedPhoto_throwsNotFound() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPendingPhoto(photoId.toString(), raidId, uploaderId);
            photo.markDeleteRequested(uploaderId, Instant.now());

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));

            assertThatThrownBy(() ->
                    photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, TrashType.CAN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND));
            then(photoRepository).should(never()).save(any());
            then(trashPhotoRepository).should(never()).save(any());
            then(eventPublisher).should(never()).publishPhotoConfirmed(any(), any());
        }

        @Test
        @DisplayName("photoId 불일치 — PHOTO_ID_MISMATCH 예외")
        void confirm_photoIdMismatch_throwsMismatch() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID wrongPhotoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPendingPhoto("actual-photo-id", raidId, uploaderId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));

            assertThatThrownBy(() ->
                    photoConfirmService.confirm(raidId, wrongPhotoId, uploaderId, objectKey, TrashType.CAN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_ID_MISMATCH));
        }

        @Test
        @DisplayName("raidId null: NullPointerException 발생")
        void confirm_nullRaidId_throwsNPE() {
            assertThatThrownBy(() ->
                    photoConfirmService.confirm(null, UUID.randomUUID(), UUID.randomUUID(), "key", TrashType.CAN))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ─────────────────────────────────────────────
    // test fixtures
    // ─────────────────────────────────────────────

    private Photo createPendingPhoto(final String id, final UUID raidId, final UUID uploaderId) {
        return Photo.builder()
                .id(id)
                .raidId(raidId)
                .uploaderId(uploaderId)
                .objectKey("key")
                .visibility(PhotoVisibility.PUBLIC)
                .fileSize(0L)
                .contentType("image/jpeg")
                .uploadedAt(Instant.now())
                .confirmed(false)
                .build();
    }

    private Photo createConfirmedPhoto(final String id, final UUID raidId, final UUID uploaderId) {
        final Photo photo = createPendingPhoto(id, raidId, uploaderId);
        photo.confirm();
        return photo;
    }

    private TrashPhoto createTrashPhoto(final UUID raidId, final String photoId, final TrashType trashType) {
        return TrashPhoto.create(UUID.randomUUID().toString(), raidId, photoId, trashType, null, null);
    }
}
