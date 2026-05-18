package kr.echoturtle.robotcollection.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotcollection.api.dto.LiveTrashPhotosInternalResponse;
import kr.echoturtle.robotcollection.api.dto.LiveTrashPhotoItem;
import kr.echoturtle.robotcollection.api.dto.LiveTrashStatsInternalResponse;
import kr.echoturtle.robotcollection.api.dto.LiveTrashStatsInternalResponse.TrashTypeCountItem;
import kr.echoturtle.robotcollection.error.RobotCollectionErrorCode;
import kr.echoturtle.robotcollection.infrastructure.persistence.RaidViewRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.TrashDetectionLiveQuery;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.LifecycleStatus;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.RaidType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 실시간 쓰레기 통계 조회 애플리케이션 서비스.
 *
 * <p>engagement-service 의 internal endpoint 가 호출하는 서비스다.
 * {@code raid_view} projection 으로 OFFICIAL + ACTIVE 조건을 검증하고,
 * {@code trash_detection} 에서 클래스별 집계 및 이미지 목록을 제공한다.</p>
 *
 * <p>LOST 상태 검출 행은 통계·사진 양쪽 모두 제외한다.</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, timeout = 5)
public class LiveTrashStatsService {

    private final RaidViewRepository raidViewRepository;
    private final TrashDetectionLiveQuery liveQuery;
    private final Clock clock;

    /**
     * 레이드 실시간 클래스별 검출 건수 통계를 반환한다.
     *
     * <p>레이드가 {@code raid_view} 에 존재하지 않거나 OFFICIAL + ACTIVE 조건을 충족하지 않으면
     * {@code RCL_001} (404) 을 던진다.</p>
     *
     * @param raidId 레이드 ID
     * @return 클래스별 검출 건수 통계 응답
     * @throws BusinessException 레이드가 존재하지 않거나 OFFICIAL + ACTIVE 가 아닌 경우
     * @since 2026-05-18
     */
    public LiveTrashStatsInternalResponse findLiveStats(final UUID raidId) {
        this.raidViewRepository.findById(raidId)
                .filter(rv -> rv.getRaidType() == RaidType.OFFICIAL)
                .filter(rv -> rv.getLifecycleStatus() == LifecycleStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(RobotCollectionErrorCode.RCL_001));

        final List<Object[]> aggregates = this.liveQuery.aggregateByClass(raidId);
        final List<TrashTypeCountItem> collectionByType = new ArrayList<>(aggregates.size());
        long totalCount = 0L;

        for (final Object[] row : aggregates) {
            final int classId = ((Number) row[0]).intValue();
            final String className = (String) row[1];
            final long count = ((Number) row[2]).longValue();
            collectionByType.add(new TrashTypeCountItem(classId, className, count));
            totalCount += count;
        }

        return new LiveTrashStatsInternalResponse(
                raidId,
                totalCount,
                List.copyOf(collectionByType),
                OffsetDateTime.now(this.clock)
        );
    }

    /**
     * 레이드의 특정 클래스 실시간 쓰레기 검출 사진 목록을 반환한다.
     *
     * <p>레이드가 {@code raid_view} 에 존재하지 않거나 OFFICIAL + ACTIVE 조건을 충족하지 않으면
     * {@code RCL_001} (404) 을 던진다.</p>
     *
     * @param raidId  레이드 ID
     * @param classId IoT vision 클래스 번호
     * @param size    최대 반환 건수 (1 이상 50 이하)
     * @return 검출 이미지 항목 목록 응답
     * @throws BusinessException 레이드가 존재하지 않거나 OFFICIAL + ACTIVE 가 아닌 경우
     * @since 2026-05-18
     */
    public LiveTrashPhotosInternalResponse findLivePhotos(final UUID raidId, final int classId, final int size) {
        this.raidViewRepository.findById(raidId)
                .filter(rv -> rv.getRaidType() == RaidType.OFFICIAL)
                .filter(rv -> rv.getLifecycleStatus() == LifecycleStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(RobotCollectionErrorCode.RCL_001));

        final List<LiveTrashPhotoItem> photos = this.liveQuery.findPhotosByClass(raidId, classId, size);
        return new LiveTrashPhotosInternalResponse(raidId, classId, photos);
    }
}
