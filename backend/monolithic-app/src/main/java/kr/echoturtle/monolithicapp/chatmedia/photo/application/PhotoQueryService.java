package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoCursorResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 사진 조회 서비스.
 *
 * <p>레이드 사진 목록 조회를 담당한다.
 * RAID_ONLY 가시성 사진은 레이드 참여자만 조회할 수 있다.</p>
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

    /**
     * 레이드의 확정된 사진 목록을 커서 페이지네이션으로 조회한다.
     *
     * <p>레이드 전체 범위에서 RAID_ONLY 사진 존재 여부를 사전에 검증한다.
     * 현재 페이지에 RAID_ONLY 사진이 없더라도 레이드에 RAID_ONLY 사진이 하나라도 존재하면
     * requesterId가 레이드 참여자인지 검증하여 다음 페이지 노출 가능성을 차단한다.
     * requesterId가 null이면 비인증 사용자로 간주하여 RAID_ONLY 사진에 접근할 수 없다.</p>
     *
     * @param raidId      조회할 레이드 ID
     * @param requesterId 조회 요청자 ID (비인증이면 null)
     * @param cursor      마지막으로 수신한 사진의 ID (null이면 첫 페이지)
     * @return 사진 커서 페이지네이션 응답
     * @throws BusinessException 레이드 미존재 시 ({@link ChatErrorCode#CHAT_RAID_NOT_FOUND}),
     *                           RAID_ONLY 접근 권한 없음 시 ({@link ChatErrorCode#PHOTO_VISIBILITY_FORBIDDEN})
     * @since 2026-04-23
     */
    public PhotoCursorResponse listPhotos(final UUID raidId, final UUID requesterId, final String cursor) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");

        if (!this.raidRepository.existsById(raidId)) {
            throw new BusinessException(ChatErrorCode.CHAT_RAID_NOT_FOUND);
        }

        final boolean raidHasRaidOnlyPhoto = this.photoRepository.existsByRaidIdAndConfirmedAndVisibility(
                raidId, true, PhotoVisibility.RAID_ONLY);

        if (raidHasRaidOnlyPhoto) {
            validateParticipation(raidId, requesterId);
        }

        final List<Photo> rawPhotos;
        if (cursor == null) {
            rawPhotos = this.photoRepository.findTop21ByRaidIdAndConfirmedOrderByIdDesc(raidId, true);
        } else {
            rawPhotos = this.photoRepository.findTop21ByRaidIdAndConfirmedAndIdLessThanOrderByIdDesc(raidId, true, cursor);
        }

        final List<PhotoResponse> responses = rawPhotos.stream()
                .map(photo -> PhotoResponse.from(
                        photo,
                        this.photoUrlAssembler.assemble(raidId, UUID.fromString(photo.getId()))
                ))
                .toList();

        return PhotoCursorResponse.of(responses, DEFAULT_PAGE_SIZE);
    }

    /**
     * 레이드 참여 여부를 검증한다.
     *
     * @param raidId      레이드 ID
     * @param requesterId 검증할 사용자 ID
     * @throws BusinessException 참여자가 아니거나 비인증 사용자인 경우 ({@link ChatErrorCode#PHOTO_VISIBILITY_FORBIDDEN})
     * @since 2026-04-23
     */
    private void validateParticipation(final UUID raidId, final UUID requesterId) {
        if (requesterId == null || !this.participationRepository.existsByRaidIdAndUserId(raidId, requesterId)) {
            throw new BusinessException(ChatErrorCode.PHOTO_VISIBILITY_FORBIDDEN);
        }
    }
}
