package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.event.PhotoConfirmedEvent;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

/**
 * {@link PhotoConfirmService} 단위 테스트.
 *
 * <p>confirm 시점의 photo 저장 / 멱등 분기 / 검증 실패 케이스를 검증한다.
 * 본 서비스는 일반 활동 사진 confirm 만 담당하므로 쓰레기 종류별 link 적재는 검증 대상이 아니다.</p>
 *
 * @since 2026-05-09
 */
@ExtendWith(MockitoExtension.class)
class PhotoConfirmServiceTest {

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PhotoUrlAssembler photoUrlAssembler;

    @Mock
    private UserService userService;

    @InjectMocks
    private PhotoConfirmService photoConfirmService;

    private UUID raidId;
    private UUID photoId;
    private UUID uploaderId;
    private String objectKey;

    @BeforeEach
    void setUp() {
        this.raidId = UUID.randomUUID();
        this.photoId = UUID.randomUUID();
        this.uploaderId = UUID.randomUUID();
        this.objectKey = "raids/" + this.raidId + "/photos/" + this.photoId + ".jpg";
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
        @DisplayName("[Happy] 정상 confirm 시 photo 저장 + 이벤트 발행이 수행된다")
        void confirm_persists_photo_and_publishes_event() {
            // Given
            final Photo pending = pendingPhoto();
            stubFindByObjectKey(pending);
            stubResponseBuilders(pending);

            // When
            final PhotoResponse response = photoConfirmService.confirm(
                    raidId, photoId, uploaderId, objectKey);

            // Then
            assertThat(response).isNotNull();
            assertThat(pending.isConfirmed()).isTrue();
            then(photoRepository).should().save(pending);
            then(eventPublisher).should().publishEvent(any(PhotoConfirmedEvent.class));
        }
    }

    @Nested
    @DisplayName("confirm — 멱등 분기 (이미 확정된 사진)")
    class IdempotentBranch {

        @Test
        @DisplayName("[Edge] 이미 confirmed 인 photo 는 save/이벤트 재발행 없이 응답만 반환한다")
        void confirm_when_already_confirmed_skips_save_and_event() {
            // Given
            final Photo already = confirmedPhoto();
            stubFindByObjectKey(already);
            given(photoUrlAssembler.assemble(any(UUID.class), any(UUID.class)))
                    .willReturn("http://localhost/img");
            given(userService.findById(uploaderId)).willReturn(stubUploader());

            // When
            photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey);

            // Then
            then(photoRepository).should(never()).save(any(Photo.class));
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
            assertThatThrownBy(() -> photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey))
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
            assertThatThrownBy(() -> photoConfirmService.confirm(raidId, photoId, uploaderId, objectKey))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ChatErrorCode.PHOTO_ID_MISMATCH);
        }
    }
}
