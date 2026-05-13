package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.application.port.RaidPhotoPermission;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermissionPort;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoDeleteStatus;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.kafka.ChatMediaEventPublisher;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

/**
 * PhotoDeleteService 단위 테스트.
 *
 * @since 2026-05-13
 */
@DisplayName("PhotoDeleteService")
class PhotoDeleteServiceTest {

    private final PhotoRepository photoRepository = mock(PhotoRepository.class);
    private final RaidPhotoPermissionPort permissionPort = mock(RaidPhotoPermissionPort.class);
    private final ChatMediaEventPublisher eventPublisher = mock(ChatMediaEventPublisher.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-05-13T00:00:00Z"), ZoneOffset.UTC);
    private final PhotoDeleteService service =
            new PhotoDeleteService(this.photoRepository, this.permissionPort, this.eventPublisher, this.clock);

    @Test
    @DisplayName("업로더가 삭제하면 soft delete 저장 후 두 outbox 이벤트를 등록한다")
    void delete_uploader_marksDeletedAndPublishesEvents() {
        final UUID raidId = UUID.randomUUID();
        final UUID photoId = UUID.randomUUID();
        final UUID uploaderId = UUID.randomUUID();
        final Photo photo = createPhoto(photoId.toString(), raidId, uploaderId);

        given(this.photoRepository.findActiveByRaidIdAndId(raidId, photoId.toString()))
                .willReturn(Optional.of(photo));
        given(this.photoRepository.save(photo)).willReturn(photo);

        this.service.delete(new PhotoDeleteCommand(raidId, photoId, uploaderId, "USER"));

        assertThat(photo.getDeleteStatus()).isEqualTo(PhotoDeleteStatus.DELETE_REQUESTED);
        assertThat(photo.getDeletedBy()).isEqualTo(uploaderId);
        assertThat(photo.getDeletedAt()).isEqualTo(this.clock.instant());
        then(this.eventPublisher).should().publishPhotoDeleted(photo);
        then(this.eventPublisher).should().publishPhotoStorageDeleteRequested(photo);
        then(this.permissionPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("권한이 없으면 저장과 outbox 등록 없이 PHOTO_DELETE_FORBIDDEN 예외를 던진다")
    void delete_noPermission_throwsForbidden() {
        final UUID raidId = UUID.randomUUID();
        final UUID photoId = UUID.randomUUID();
        final UUID uploaderId = UUID.randomUUID();
        final UUID requesterId = UUID.randomUUID();
        final Photo photo = createPhoto(photoId.toString(), raidId, uploaderId);

        given(this.photoRepository.findActiveByRaidIdAndId(raidId, photoId.toString()))
                .willReturn(Optional.of(photo));
        given(this.permissionPort.resolve(raidId, requesterId, "USER"))
                .willReturn(new RaidPhotoPermission(raidId, requesterId, UUID.randomUUID(), null, true, false));

        assertThatThrownBy(() -> this.service.delete(new PhotoDeleteCommand(raidId, photoId, requesterId, "USER")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ChatMediaErrorCode.PHOTO_DELETE_FORBIDDEN));

        then(this.photoRepository).should(never()).save(photo);
        then(this.eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("활성 사진이 없으면 PHOTO_NOT_FOUND 예외를 던진다")
    void delete_missingPhoto_throwsNotFound() {
        final UUID raidId = UUID.randomUUID();
        final UUID photoId = UUID.randomUUID();
        final UUID requesterId = UUID.randomUUID();

        given(this.photoRepository.findActiveByRaidIdAndId(raidId, photoId.toString()))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> this.service.delete(new PhotoDeleteCommand(raidId, photoId, requesterId, "USER")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ChatMediaErrorCode.PHOTO_NOT_FOUND));
    }

    private Photo createPhoto(final String id, final UUID raidId, final UUID uploaderId) {
        return Photo.builder()
                .id(id)
                .raidId(raidId)
                .uploaderId(uploaderId)
                .objectKey("raids/" + raidId + "/photos/photo.jpg")
                .visibility(PhotoVisibility.PUBLIC)
                .fileSize(0L)
                .contentType("image/jpeg")
                .uploadedAt(Instant.now(this.clock))
                .confirmed(true)
                .deleteStatus(PhotoDeleteStatus.ACTIVE)
                .build();
    }
}
