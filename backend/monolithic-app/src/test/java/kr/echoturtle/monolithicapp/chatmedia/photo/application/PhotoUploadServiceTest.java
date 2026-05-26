package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.ChatMediaStorageService.StoredChatMedia;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.event.PhotoConfirmedEvent;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

/**
 * {@link PhotoUploadService} 단위 테스트.
 *
 * <p>2026-05 Phase 8-B-2 (S3 presigned + confirm → multipart 1-step 통합) 후의 테스트.
 * 권한 검증(raid 참여자/호스트), 디스크 저장 위임, {@link PhotoConfirmedEvent} 발행을 검증한다.</p>
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PhotoUploadServiceTest {

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private ChatMediaStorageService chatMediaStorageService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PhotoUrlAssembler photoUrlAssembler;

    @Mock
    private UserService userService;

    @InjectMocks
    private PhotoUploadService photoUploadService;

    private UUID raidId;
    private UUID uploaderId;
    private UUID hostId;
    private UUID photoId;
    private MultipartFile file;
    private Raid raid;

    @BeforeEach
    void setUp() {
        this.raidId = UUID.randomUUID();
        this.uploaderId = UUID.randomUUID();
        this.hostId = UUID.randomUUID();
        this.photoId = UUID.fromString("01900000-0000-7000-8000-000000000001");
        this.file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", "stub".getBytes());

        this.raid = org.mockito.Mockito.mock(Raid.class);
        given(this.raid.getCreatorId()).willReturn(this.hostId);
        given(this.raid.getId()).willReturn(this.raidId);
    }

    private void stubStorageStore() {
        given(chatMediaStorageService.store(any(MultipartFile.class)))
                .willReturn(new StoredChatMedia("2026/05/22/" + photoId + ".jpg", "image/jpeg", 4L));
    }

    private void stubResponseBuilders() {
        given(uuidV7Generator.next()).willReturn(photoId);
        given(photoRepository.save(any())).willAnswer(inv -> inv.getArgument(0));
        given(photoUrlAssembler.assemble(any(UUID.class), any(UUID.class)))
                .willReturn("http://localhost/api/v1/chat/raids/" + raidId + "/photos/" + photoId + "/binary");
        given(userService.findById(uploaderId)).willReturn(new UserResponse(
                uploaderId, "REGISTERED", "USER",
                null, null, "테스터", null, null, null, null, null));
    }

    // ============================================================
    // Happy path
    // ============================================================

    @Nested
    @DisplayName("upload — 정상 흐름")
    class HappyPath {

        @Test
        @DisplayName("[Happy] 참여자가 PUBLIC 사진 업로드 시 저장 + 이벤트 발행 + confirmed=true 응답")
        void participant_uploads_public_photo() {
            // given
            given(raidRepository.findById(raidId)).willReturn(Optional.of(raid));
            given(participationRepository.existsByRaidIdAndUserId(raidId, uploaderId)).willReturn(true);
            stubStorageStore();
            stubResponseBuilders();

            // when
            final PhotoResponse response = photoUploadService.upload(
                    raidId, uploaderId, PhotoVisibility.PUBLIC, file);

            // then
            assertThat(response).isNotNull();
            assertThat(response.photoId()).isEqualTo(photoId);
            assertThat(response.visibility()).isEqualTo(PhotoVisibility.PUBLIC);
            then(chatMediaStorageService).should().store(file);
            then(photoRepository).should().save(any());
            then(eventPublisher).should().publishEvent(any(PhotoConfirmedEvent.class));
        }

        @Test
        @DisplayName("[Happy] 호스트가 RAID_ONLY 사진 업로드 시 정상 처리된다")
        void host_uploads_raid_only_photo() {
            // given
            given(raidRepository.findById(raidId)).willReturn(Optional.of(raid));
            stubStorageStore();
            stubResponseBuilders();

            // when
            final PhotoResponse response = photoUploadService.upload(
                    raidId, hostId, PhotoVisibility.RAID_ONLY, file);

            // then
            assertThat(response.visibility()).isEqualTo(PhotoVisibility.RAID_ONLY);
            then(eventPublisher).should().publishEvent(any(PhotoConfirmedEvent.class));
        }
    }

    // ============================================================
    // Negative — 권한 / 검증 실패
    // ============================================================

    @Nested
    @DisplayName("upload — 권한 실패")
    class PermissionFailure {

        @Test
        @DisplayName("[Negative] 비참여자 (외부인) 업로드는 PHOTO_VISIBILITY_FORBIDDEN 을 던진다 — 디스크 저장도 호출되지 않는다")
        void outsider_upload_rejected() {
            // given
            given(raidRepository.findById(raidId)).willReturn(Optional.of(raid));
            given(participationRepository.existsByRaidIdAndUserId(raidId, uploaderId)).willReturn(false);

            // when & then
            assertThatThrownBy(() -> photoUploadService.upload(
                    raidId, uploaderId, PhotoVisibility.PUBLIC, file))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ChatErrorCode.PHOTO_VISIBILITY_FORBIDDEN);

            then(chatMediaStorageService).should(never()).store(any());
            then(photoRepository).should(never()).save(any());
            then(eventPublisher).should(never()).publishEvent(any());
        }

        @Test
        @DisplayName("[Negative] 존재하지 않는 레이드면 CHAT_RAID_NOT_FOUND 를 던진다")
        void missing_raid_rejected() {
            // given
            given(raidRepository.findById(raidId)).willReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> photoUploadService.upload(
                    raidId, uploaderId, PhotoVisibility.PUBLIC, file))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ChatErrorCode.CHAT_RAID_NOT_FOUND);
        }

        @Test
        @DisplayName("[Negative] storage 가 ChatMediaValidationException 을 던지면 그대로 전파된다 — DB 저장 없음")
        void storage_validation_failure_propagates() {
            // given
            given(raidRepository.findById(raidId)).willReturn(Optional.of(raid));
            given(participationRepository.existsByRaidIdAndUserId(raidId, uploaderId)).willReturn(true);
            given(chatMediaStorageService.store(any())).willThrow(
                    new ChatMediaValidationException(ChatErrorCode.PHOTO_MIME_INVALID, "GIF rejected"));

            // when & then
            assertThatThrownBy(() -> photoUploadService.upload(
                    raidId, uploaderId, PhotoVisibility.PUBLIC, file))
                    .isInstanceOf(ChatMediaValidationException.class)
                    .extracting("errorCode")
                    .isEqualTo(ChatErrorCode.PHOTO_MIME_INVALID);

            then(photoRepository).should(never()).save(any());
            then(eventPublisher).should(never()).publishEvent(any());
        }

        @Test
        @DisplayName("[Negative] null 인자는 NullPointerException")
        void null_args_throw_npe() {
            assertThatThrownBy(() -> photoUploadService.upload(null, uploaderId, PhotoVisibility.PUBLIC, file))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> photoUploadService.upload(raidId, null, PhotoVisibility.PUBLIC, file))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> photoUploadService.upload(raidId, uploaderId, null, file))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> photoUploadService.upload(raidId, uploaderId, PhotoVisibility.PUBLIC, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
