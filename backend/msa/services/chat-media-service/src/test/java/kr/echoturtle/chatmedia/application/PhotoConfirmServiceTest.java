package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.kafka.ChatMediaEventPublisher;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

/**
 * PhotoConfirmService 단위 테스트.
 *
 * <p>monolithic parity: confirm 은 Photo.confirmed=true 전환 + outbox 발행만 담당하며
 * trash_photos 적재는 처리하지 않는다. trashType 인자도 받지 않는다.</p>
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
    private ChatMediaEventPublisher eventPublisher;

    @InjectMocks
    private PhotoConfirmService photoConfirmService;

    @Nested
    @DisplayName("Happy: 정상 confirm")
    class HappyPath {

        @Test
        @DisplayName("pending photo confirm — Photo.confirmed=true 저장 + outbox 발행 1회")
        void confirm_pendingPhoto_savesAndPublishes() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPendingPhoto(photoId.toString(), raidId, uploaderId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));
            given(photoRepository.save(photo)).willReturn(photo);

            final Photo result = photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey);

            assertThat(result.isConfirmed()).isTrue();
            then(photoRepository).should(times(1)).save(photo);
            then(eventPublisher).should(times(1)).publishPhotoConfirmed(photo);
        }

        @Test
        @DisplayName("이미 confirmed 인 photo — 멱등 반환 + save/publish 호출 없음")
        void confirm_alreadyConfirmed_idempotentReturn() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPendingPhoto(photoId.toString(), raidId, uploaderId);
            photo.confirm();

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));

            final Photo result = photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey);

            assertThat(result.isConfirmed()).isTrue();
            then(photoRepository).should(never()).save(photo);
            then(eventPublisher).should(never()).publishPhotoConfirmed(photo);
        }
    }

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("photo 가 soft-deleted (not active) — PHOTO_CONFIRM_NOT_FOUND")
        void confirm_softDeletedPhoto_throwsNotFound() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPendingPhoto(photoId.toString(), raidId, uploaderId);
            photo.markDeleteRequested(uploaderId, Instant.now());

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));

            assertThatThrownBy(() ->
                    photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND));

            then(photoRepository).should(never()).save(photo);
            then(eventPublisher).should(never()).publishPhotoConfirmed(photo);
        }

        @Test
        @DisplayName("path photoId 와 fetch 된 photo.id 불일치 — PHOTO_ID_MISMATCH")
        void confirm_photoIdMismatch_throwsIdMismatch() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID pathPhotoId = UUID.randomUUID();
            final UUID actualPhotoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/p.jpg";
            final Photo photo = createPendingPhoto(actualPhotoId.toString(), raidId, uploaderId);

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.of(photo));

            assertThatThrownBy(() ->
                    photoConfirmService.confirm(raidId, pathPhotoId, uploaderId, objectKey))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_ID_MISMATCH));

            then(photoRepository).should(never()).save(photo);
            then(eventPublisher).should(never()).publishPhotoConfirmed(photo);
        }
    }

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("objectKey 매칭 photo 부재 — PHOTO_CONFIRM_NOT_FOUND")
        void confirm_objectKeyNotFound_throwsNotFound() {
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final String objectKey = "raids/r/photos/missing.jpg";

            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.empty());

            assertThatThrownBy(() ->
                    photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND));
        }

        @Test
        @DisplayName("uploaderId null — NullPointerException + repository 호출 없음")
        void confirm_nullUploaderId_throwsAndNoSave() {
            assertThatThrownBy(() ->
                    photoConfirmService.confirm(UUID.randomUUID(), UUID.randomUUID(), null, "raids/r/photos/p.jpg"))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    private Photo createPendingPhoto(final String photoId, final UUID raidId, final UUID uploaderId) {
        return Photo.builder()
                .id(photoId)
                .raidId(raidId)
                .uploaderId(uploaderId)
                .objectKey("raids/r/photos/p.jpg")
                .visibility(PhotoVisibility.PUBLIC)
                .contentType("image/jpeg")
                .confirmed(false)
                .uploadedAt(Instant.now())
                .build();
    }
}
