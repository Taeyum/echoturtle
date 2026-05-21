package kr.echoturtle.monolithicapp.robotcollection.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.application.ParticipationQueryService;
import kr.echoturtle.monolithicapp.engagement.application.RaidQueryService;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.robotcollection.dto.HeatmapDetailResponse;
import kr.echoturtle.monolithicapp.robotcollection.dto.HeatmapDetailResponse.HeatmapPoint;
import kr.echoturtle.monolithicapp.robotcollection.dto.HeatmapDetailResponse.Stats;
import kr.echoturtle.monolithicapp.robotcollection.dto.HeatmapDetailResponse.TrashTypeStat;
import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTile;
import kr.echoturtle.monolithicapp.robotcollection.domain.TrashType;
import kr.echoturtle.monolithicapp.robotcollection.error.RobotCollectionErrorCode;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.CollectionEventRepository;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.HeatmapRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 레이드별 히트맵 상세 조회 서비스.
 *
 * <p>레이드 존재 여부 검증, {@link TrashType} 유효성 검사, 타일 목록 조회,
 * 참여자 수·쓰레기 유형별 통계 집계를 담당한다. 모든 메서드는 읽기 전용 트랜잭션으로 실행된다.</p>
 *
 * <p>engagement 도메인의 저장소(RaidRepository, ParticipationRepository)를 직접 참조하지 않고
 * {@link RaidQueryService}, {@link ParticipationQueryService} ACL을 통해 접근한다
 * (cross-domain 의존 격리). 참여자 수 조회는 배치 메서드({@link ParticipationQueryService#countActiveByRaidIds})를
 * 사용하여 N+1 문제를 방지한다.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HeatmapService {

    private static final List<ParticipationStatus> ACTIVE_STATUSES =
            List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED, ParticipationStatus.COMPLETED);

    private final HeatmapRepository heatmapRepository;
    private final CollectionEventRepository eventRepository;
    private final RaidQueryService raidQueryService;
    private final ParticipationQueryService participationQueryService;

    /**
     * 레이드 ID 기준 히트맵 상세를 조회한다.
     *
     * @param raidId    레이드 ID. null이면 {@link NullPointerException}
     * @param date      조회 기준 날짜. null이면 전체 기간 조회
     * @param trashType 쓰레기 유형 필터 문자열. null이면 전체 유형 조회. {@link TrashType} 열거값 외 값이면 {@code RCL_004(400)}
     * @return 히트맵 상세 응답 DTO. never {@code null}
     * @throws BusinessException raidId에 해당하는 레이드가 없는 경우 (RCL_001, HTTP 404)
     * @throws BusinessException trashType이 유효하지 않은 값인 경우 (RCL_004, HTTP 400)
     * @since 2026-04-23
     */
    public HeatmapDetailResponse detail(final UUID raidId, final LocalDate date, final String trashType) {
        Objects.requireNonNull(raidId, "raidId는 null일 수 없습니다.");

        if (trashType != null) {
            try {
                TrashType.valueOf(trashType);
            } catch (IllegalArgumentException e) {
                throw new BusinessException(RobotCollectionErrorCode.RCL_004);
            }
        }

        final Raid raid = this.raidQueryService.findById(raidId)
                .orElseThrow(() -> new BusinessException(RobotCollectionErrorCode.RCL_001));

        final List<HeatmapTile> tiles = this.resolveTiles(raidId, date, trashType);
        final List<HeatmapPoint> points = tiles.stream()
                .map(HeatmapPoint::from)
                .toList();

        final long totalCount = this.eventRepository.sumCountByRaidId(raidId);
        final Map<UUID, Long> participantCounts =
                this.participationQueryService.countActiveByRaidIds(List.of(raidId), ACTIVE_STATUSES);
        final long participants = participantCounts.getOrDefault(raidId, 0L);

        final List<Object[]> typeAgg = this.eventRepository.aggregateByRaidTrashType(raidId);
        final List<TrashTypeStat> collectionByType;
        if (typeAgg.isEmpty()) {
            collectionByType = Collections.emptyList();
        } else {
            collectionByType = typeAgg.stream()
                    .map(row -> {
                        final String type = (String) row[0];
                        final long count = ((Number) row[1]).longValue();
                        return TrashTypeStat.of(type, count, totalCount);
                    })
                    .toList();
        }

        // uncollected: 현재 미지원 — 후속 작업 시 활성화 예정 (pickup_event.status='QUEUED' count 등)
        final Stats summary = new Stats(totalCount, participants, points.size(), null);

        return new HeatmapDetailResponse(raidId, raid.getTitle(), date, summary, points, collectionByType);
    }

    /**
     * date, trashType 조합에 따라 적절한 Repository 메서드를 호출하여 타일 목록을 반환한다.
     *
     * @param raidId    레이드 ID
     * @param date      날짜 필터 (null이면 전체)
     * @param trashType 쓰레기 유형 필터 (null이면 전체)
     * @return 히트맵 타일 목록
     * @since 2026-04-23
     */
    private List<HeatmapTile> resolveTiles(final UUID raidId, final LocalDate date, final String trashType) {
        if (date != null && trashType != null) {
            return this.heatmapRepository.findByIdRaidIdAndIdTileDayAndIdTrashType(raidId, date, trashType);
        }
        if (date != null) {
            return this.heatmapRepository.findByIdRaidIdAndIdTileDay(raidId, date);
        }
        return this.heatmapRepository.findByIdRaidId(raidId);
    }
}
