package kr.echoturtle.chatmedia.api;

import kr.echoturtle.chatmedia.api.dto.PhotoCursorResponse;
import kr.echoturtle.chatmedia.application.PhotoBinaryService;
import kr.echoturtle.chatmedia.application.PhotoConfirmService;
import kr.echoturtle.chatmedia.application.PhotoDeleteService;
import kr.echoturtle.chatmedia.application.PhotoService;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermissionPort;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.projection.UploaderProfileResolver;
import kr.echoturtle.chatmedia.infrastructure.projection.UploaderProfileSnapshot;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;

/**
 * ChatPhotoController 단위 테스트.
 *
 * @since 2026-05-13
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ChatPhotoController")
class ChatPhotoControllerTest {

    @Mock
    private PhotoService photoService;

    @Mock
    private PhotoConfirmService photoConfirmService;

    @Mock
    private PhotoDeleteService photoDeleteService;

    @Mock
    private PhotoBinaryService photoBinaryService;

    @Mock
    private RaidPhotoPermissionPort raidPhotoPermissionPort;

    @Mock
    private UploaderProfileResolver uploaderProfileResolver;

    @Mock
    private PhotoStoragePort photoStoragePort;

    @InjectMocks
    private ChatPhotoController controller;

    @Test
    @DisplayName("권한 source unavailable 시 public-only 조회하되 업로더 canDelete 는 true")
    void list_permissionUnavailable_publicOnlyButUploaderCanDelete() {
        final UUID raidId = UUID.randomUUID();
        final UUID uploaderId = UUID.randomUUID();
        final UserPrincipal principal = new UserPrincipal(uploaderId, "USER", "ACTIVE", null);
        final Photo photo = createPhoto(UUID.randomUUID().toString(), raidId, uploaderId);
        final UploaderProfileSnapshot profile = new UploaderProfileSnapshot(uploaderId, "tester", null, 1L);

        given(raidPhotoPermissionPort.resolve(raidId, uploaderId, "USER"))
                .willThrow(new BusinessException(ChatMediaErrorCode.PHOTO_PERMISSION_UNAVAILABLE));
        given(photoService.listPhotos(raidId, false, null, 21)).willReturn(List.of(photo));
        given(uploaderProfileResolver.resolveAll(anyCollection())).willReturn(Map.of(uploaderId, profile));

        final PhotoCursorResponse response = controller.list(raidId, null, 20, principal);

        assertThat(response.photos()).hasSize(1);
        assertThat(response.photos().get(0).canDelete()).isTrue();
    }

    private Photo createPhoto(final String id, final UUID raidId, final UUID uploaderId) {
        final Photo photo = Photo.builder()
                .id(id)
                .raidId(raidId)
                .uploaderId(uploaderId)
                .objectKey("raids/r/photos/p.jpg")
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
