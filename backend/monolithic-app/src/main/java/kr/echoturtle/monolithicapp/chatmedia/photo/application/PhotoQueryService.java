package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoCursorResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 사진 조회 서비스.
 *
 * <p>레이드 사진 목록 조회를 담당한다.
 * RAID_ONLY 가시성 사진은 레이드 참여자만 조회할 수 있으며,
 * 비참여자에게는 PUBLIC 사진만 노출한다.</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhotoQueryService {

    /** Top21 fetch 결과에서 pageSize+1번째 존재 여부로 hasNext를 판정한다. */
    private static final int DEFAULT_PAGE_SIZE = 20;

    private final PhotoRepository photoRepository;
    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final PhotoUrlAssembler photoUrlAssembler;
    private final UserService userService;

    /**
     * 레이드의 확정된 사진 목록을 커서 페이지네이션으로 조회한다.
     *
     * <p>레이드 전체 범위에 RAID_ONLY 사진이 존재하더라도,
     * 비참여자에게는 PUBLIC 사진만 필터링하여 반환한다.
     * requesterId가 null이면 비인증 사용자로 간주한다.</p>
     *
     * @param raidId      조회할 레이드 ID
     * @param requesterId 조회 요청자 ID (비인증이면 null)
     * @param cursor      마지막으로 수신한 사진의 ID (null이면 첫 페이지)
     * @return 사진 커서 페이지네이션 응답
     * @throws BusinessException 레이드 미존재 시 ({@link ChatErrorCode#CHAT_RAID_NOT_FOUND})
     * @since 2026-04-23
     */
    public PhotoCursorResponse listPhotos(
            final UUID raidId,
            final UUID requesterId,
            final String requesterRole,
            final String cursor
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");

        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_RAID_NOT_FOUND));

        final boolean raidHasRaidOnlyPhoto = this.photoRepository.existsByRaidIdAndConfirmedAndVisibility(
                raidId, true, PhotoVisibility.RAID_ONLY);
        final boolean canReadRaidOnly = !raidHasRaidOnlyPhoto
                || isHostOrParticipant(raid, requesterId)
                || isAdminRole(requesterRole);

        final List<Photo> rawPhotos;
        if (canReadRaidOnly) {
            if (cursor == null) {
                rawPhotos = this.photoRepository.findTop21ByRaidIdAndConfirmedOrderByIdDesc(raidId, true);
            } else {
                rawPhotos = this.photoRepository.findTop21ByRaidIdAndConfirmedAndIdLessThanOrderByIdDesc(raidId, true, cursor);
            }
        } else {
            if (cursor == null) {
                rawPhotos = this.photoRepository.findTop21ByRaidIdAndConfirmedAndVisibilityOrderByIdDesc(
                        raidId, true, PhotoVisibility.PUBLIC);
            } else {
                rawPhotos = this.photoRepository.findTop21ByRaidIdAndConfirmedAndVisibilityAndIdLessThanOrderByIdDesc(
                        raidId, true, PhotoVisibility.PUBLIC, cursor);
            }
        }

        final Map<UUID, UserResponse> usersById = this.userService.findByIdIn(
                rawPhotos.stream().map(Photo::getUploaderId).collect(Collectors.toSet()));

        final List<PhotoResponse> responses = rawPhotos.stream()
                .map(photo -> PhotoResponse.from(
                        photo,
                        this.photoUrlAssembler.assemble(raidId, UUID.fromString(photo.getId())),
                        usersById.get(photo.getUploaderId()),
                        canDelete(photo, raid, requesterId, requesterRole)
                ))
                .toList();

        return PhotoCursorResponse.of(responses, DEFAULT_PAGE_SIZE);
    }

    /**
     * 레이드 참여 여부를 확인한다.
     *
     * @param raidId      레이드 ID
     * @param requesterId 검증할 사용자 ID
     */
    private boolean isHostOrParticipant(final Raid raid, final UUID requesterId) {
        if (requesterId == null) {
            return false;
        }

        return requesterId.equals(raid.getCreatorId())
                || this.participationRepository.existsByRaidIdAndUserId(raid.getId(), requesterId);
    }

    private boolean canDelete(final Photo photo, final Raid raid, final UUID requesterId, final String requesterRole) {
        if (requesterId == null) {
            return false;
        }

        return requesterId.equals(photo.getUploaderId())
                || requesterId.equals(raid.getCreatorId())
                || isAdminRole(requesterRole);
    }

    private boolean isAdminRole(final String role) {
        return "ADMIN".equals(role) || "SUPER_ADMIN".equals(role);
    }
}
