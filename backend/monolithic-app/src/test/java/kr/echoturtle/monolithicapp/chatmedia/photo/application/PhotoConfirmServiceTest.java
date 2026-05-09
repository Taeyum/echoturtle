package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.TrashPhoto;
import kr.echoturtle.monolithicapp.chatmedia.photo.event.PhotoConfirmedEvent;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.TrashPhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

/**
 * {@link PhotoConfirmService} 단위 테스트.
 *
 * <p>confirm 시점의 photo 저장 / 종류별 link 적재 / 멱등 분기 / 검증 실패 케이스를 검증한다.</p>
 *
 * @since 2026-05-09
 */
@ExtendWith(MockitoExtension.class)
class PhotoConfirmServiceTest {

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private TrashPhotoRepository trashPhotoRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PhotoUrlAssembler photoUrlAssembler;

    @Mock
    private UserService userService;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @InjectMocks
    private PhotoConfirmService photoConfirmService;

    private UUID raidId;
    private UUID photoId;
    private UUID uploaderId;
    private String objectKey;
    private TrashReportType trashType;
    private UUID linkUuid;

    @BeforeEach
    void setUp() {
        this.raidId = UUID.randomUUID();
        this.photoId = UUID.randomUUID();
        this.uploaderId = UUID.randomUUID();
        this.objectKey = "raids/" + this.raidId + "/photos/" + this.photoId + ".jpg";
        this.trashType = TrashReportType.CIGARETTE;
        this.linkUuid = UUID.randomUUID();
    }

    private Photo pendingPhoto() {
        return Photo.createPending(
                this.photoId.toString(), this.raidId, this.uploaderId,
                this.objectKey, PhotoVisibility.PUBLIC, "image/jpeg");
    }

    private Photo confirmedPhoto() {
        final Photo photo = pendingPhoto();
        photo.confirm();
        return photo;
    }

    private void stubFindByObjectKey(final Photo photo) {
        given(this.photoRepository.findByRaidIdAndUploaderIdAndObjectKey(this.raidId, this.uploaderId, this.objectKey))
                .willReturn(Optional.of(photo));
    }

    private void stubResponseBuilders(final Photo photo) {
        given(this.photoRepository.save(any(Photo.class))).willReturn(photo);
        given(this.photoUrlAssembler.assemble(any(UUID.class), any(UUID.class)))
                .willReturn("http://localhost/api/v1/chat/raids/" + this.raidId + "/photos/" + this.photoId + "/binary");
        given(this.userService.findById(this.uploaderId)).willReturn(stubUploader());
    }

    private UserResponse stubUploader() {
        return new UserResponse(
                this.uploaderId, "REGISTERED", "USER",
                null, null, "테스터", null, null, null, null, null);
    }

    @Nested
    @DisplayName("confirm — 신규 확정 흐름")
    class HappyPath {

        @Test
        @DisplayName("[Happy] 정상 confirm 시 photo 저장 + 종류별 link 적재 + 이벤트 발행이 모두 수행된다")
        void confirm_persists_photo_link_and_publishes_event() {
            // Given
            final Photo pending = pendingPhoto();
            stubFindByObjectKey(pending);
            stubResponseBuilders(pending);
            given(uuidV7Generator.next()).willReturn(linkUuid);

            // When
            final PhotoResponse response = photoConfirmService.confirm(
                    raidId, photoId, uploaderId, objectKey, trashType);

            // Then
            assertThat(response).isNotNull();
            assertThat(pending.isConfirmed()).isTrue();
            then(photoRepository).should().save(pending);
            then(eventPublisher).should().publishEvent(any(PhotoConfirmedEvent.class));
        }

        @Test
        @DisplayName("[Happy] 적재된 link 는 raidId/photoId/trashType 을 보존한다")
        void confirm_link_preserves_raid_photo_trashtype_fields() {
            // Given
            final Photo pending = pendingPhoto();
            stubFindByObjectKey(pending);
            stubResponseBuilders(pending);
            given(uuidV7Generator.next()).willReturn(linkUuid);

            // When
            photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, trashType);

            // Then
            final ArgumentCaptor<TrashPhoto> linkCaptor = ArgumentCaptor.forClass(TrashPhoto.class);
            then(trashPhotoRepository).should().save(linkCaptor.capture());
            final TrashPhoto saved = linkCaptor.getValue();
            assertThat(saved.getRaidId()).isEqualTo(raidId);
            assertThat(saved.getPhotoId()).isEqualTo(photoId.toString());
            assertThat(saved.getTrashType()).isEqualTo(trashType);
            assertThat(saved.getCollectionEventId()).isNull();
            assertThat(saved.getDetectionId()).isNull();
            assertThat(saved.getId()).isEqualTo(linkUuid.toString());
        }
    }

    @Nested
    @DisplayName("confirm — 멱등 분기 (이미 확정된 사진)")
    class IdempotentBranch {

        @Test
        @DisplayName("[Edge] 이미 confirmed 인 photo 는 link 추가 적재 없이 응답만 반환한다")
        void confirm_when_already_confirmed_skips_link_and_event() {
            // Given
            final Photo already = confirmedPhoto();
            stubFindByObjectKey(already);
            given(photoUrlAssembler.assemble(any(UUID.class), any(UUID.class)))
                    .willReturn("http://localhost/img");
            given(userService.findById(uploaderId)).willReturn(stubUploader());

            // When
            photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, trashType);

            // Then
            then(photoRepository).should(never()).save(any(Photo.class));
            then(trashPhotoRepository).should(never()).save(any(TrashPhoto.class));
            then(eventPublisher).should(never()).publishEvent(any(PhotoConfirmedEvent.class));
        }
    }

    @Nested
    @DisplayName("confirm — 검증 실패 케이스")
    class ValidationFailures {

        @Test
        @DisplayName("[Negative] objectKey 매칭 photo 가 없으면 PHOTO_CONFIRM_NOT_FOUND 를 던진다")
        void confirm_when_no_match_throws_PHOTO_CONFIRM_NOT_FOUND() {
            // Given
            given(photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey))
                    .willReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, trashType))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ChatErrorCode.PHOTO_CONFIRM_NOT_FOUND);
        }

        @Test
        @DisplayName("[Negative] fetched photo.id 와 path photoId 가 불일치하면 PHOTO_ID_MISMATCH 를 던진다")
        void confirm_when_photoId_mismatch_throws_PHOTO_ID_MISMATCH() {
            // Given
            final Photo other = Photo.createPending(
                    UUID.randomUUID().toString(), raidId, uploaderId, objectKey,
                    PhotoVisibility.PUBLIC, "image/jpeg");
            stubFindByObjectKey(other);

            // When & Then
            assertThatThrownBy(() -> photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, trashType))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ChatErrorCode.PHOTO_ID_MISMATCH);
        }

        @Test
        @DisplayName("[Negative] trashType 이 null 이면 NullPointerException 을 던진다")
        void confirm_when_trashType_null_throws_NPE() {
            // When & Then
            assertThatNullPointerException()
                    .isThrownBy(() -> photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey, null));
        }
    }
}
