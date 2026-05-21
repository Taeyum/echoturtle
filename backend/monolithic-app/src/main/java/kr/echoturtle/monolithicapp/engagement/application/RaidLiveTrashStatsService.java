package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.RaidLiveTrashPhotosResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidLiveTrashPhotosResponse.DetectionPhotoItem;
import kr.echoturtle.monolithicapp.engagement.dto.RaidLiveTrashStatsResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidLiveTrashStatsResponse.TrashTypeCount;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.iot.application.TrashClassMapper;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.iot.domain.vo.TrashClass;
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
 * Query service for active raid live trash stats.
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, timeout = 5)
public class RaidLiveTrashStatsService {

    private final RaidRepository raidRepository;
    private final TrashDetectionRepository trashDetectionRepository;
    private final Clock clock;

    /**
     * Returns current trash counts detected since the raid started.
     *
     * @param raidId raid ID
     * @return current live trash stats
     * @throws BusinessException when raid does not exist
     * @since 2026-05
     */
    public RaidLiveTrashStatsResponse findLiveStats(final UUID raidId) {
        this.raidRepository.findById(raidId)
                .filter(raid -> raid.getRaidType() == RaidType.OFFICIAL)
                .filter(raid -> raid.getStatus() == RaidStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

        final List<Object[]> aggregates = this.trashDetectionRepository.aggregateByRaidClassId(raidId);
        final List<TrashTypeCount> collectionByType = new ArrayList<>(aggregates.size());
        long totalCount = 0L;

        for (final Object[] row : aggregates) {
            final int classId = ((Number) row[0]).intValue();
            final String className = String.valueOf(row[1]);
            final long count = ((Number) row[2]).longValue();
            try {
                final TrashReportType reportType =
                        TrashClassMapper.fromTrashClass(TrashClass.fromClassId(classId));
                collectionByType.add(new TrashTypeCount(classId, className, reportType.label(), count));
                totalCount += count;
            } catch (final IllegalArgumentException ex) {
                log.warn("live trash stats: unsupported trash_detection class_id skipped classId={} count={}",
                        classId, count);
            }
        }

        return new RaidLiveTrashStatsResponse(
                raidId,
                totalCount,
                List.copyOf(collectionByType),
                OffsetDateTime.now(this.clock)
        );
    }

    /**
     * Returns photos linked to a live active raid trash type.
     *
     * @param raidId raid ID
     * @param classId IoT vision class id
     * @param size page size
     * @return IoT detection photos
     * @since 2026-05
     */
    public RaidLiveTrashPhotosResponse findLiveTrashPhotos(
            final UUID raidId,
            final int classId,
            final int size
    ) {
        this.raidRepository.findById(raidId)
                .filter(raid -> raid.getRaidType() == RaidType.OFFICIAL)
                .filter(raid -> raid.getStatus() == RaidStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

        final TrashReportType trashType = TrashClassMapper.fromTrashClass(TrashClass.fromClassId(classId));
        final List<DetectionPhotoItem> items = this.trashDetectionRepository
                .findDetectionPhotosByRaidAndClassId(raidId, classId, size)
                .stream()
                .map(view -> new DetectionPhotoItem(
                        view.detectionId(),
                        view.classId(),
                        view.className(),
                        trashType.label(),
                        view.imageUrl(),
                        view.observedAt()))
                .toList();

        return new RaidLiveTrashPhotosResponse(raidId, classId, trashType.label(), items);
    }
}
