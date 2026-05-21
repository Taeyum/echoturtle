package kr.echoturtle.engagement.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.LivePhotosResult;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.LiveStatsResult;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 레이드 실시간 쓰레기 통계 조회 애플리케이션 서비스.
 *
 * <p>robot-collection-service 의 internal API 를 {@link RobotCollectionLiveTrashPort} 를 통해 호출하여
 * 실시간 쓰레기 통계와 사진 목록을 Port 레이어 결과 타입으로 반환한다. API 응답 매핑은
 * 호출자 (controller) 가 수행하여 application → api 역방향 의존성을 차단한다.</p>
 *
 * <p>cross-service 호출은 트랜잭션 밖에서 수행한다.
 * robot-collection-service 가 레이드를 찾지 못하면 {@code ENG_001}(RAID_NOT_FOUND) 를 던진다.</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LiveTrashStatsQueryService {

    private final RobotCollectionLiveTrashPort robotCollectionPort;

    /**
     * 레이드 실시간 클래스별 쓰레기 검출 건수 통계를 반환한다.
     *
     * <p>robot-collection-service 가 레이드를 찾지 못하거나 OFFICIAL + ACTIVE 조건을 충족하지
     * 않으면 {@code ENG_001} (404) 을 던진다.</p>
     *
     * @param raidId 레이드 ID
     * @return Port 레이어 통계 결과 (성공 케이스만)
     * @throws BusinessException 레이드가 존재하지 않거나 OFFICIAL + ACTIVE 가 아닌 경우 (ENG_001)
     * @since 2026-05-18
     */
    public LiveStatsResult.Ok findLiveStats(final UUID raidId) {
        final LiveStatsResult result = this.robotCollectionPort.fetchLiveStats(raidId);

        return switch (result) {
            case RobotCollectionLiveTrashPort.RaidNotFoundUpstream ignored -> {
                log.debug("live stats 조회 실패 — 레이드 미존재 또는 OFFICIAL+ACTIVE 아님 raidId={}", raidId);
                throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
            }
            case LiveStatsResult.Ok ok -> ok;
        };
    }

    /**
     * 레이드의 특정 클래스 실시간 쓰레기 검출 사진 목록을 반환한다.
     *
     * <p>robot-collection-service 가 레이드를 찾지 못하거나 OFFICIAL + ACTIVE 조건을 충족하지
     * 않으면 {@code ENG_001} (404) 을 던진다.</p>
     *
     * @param raidId  레이드 ID
     * @param classId IoT vision 클래스 번호
     * @param size    최대 반환 건수 (1~50)
     * @return Port 레이어 사진 목록 결과 (성공 케이스만)
     * @throws BusinessException 레이드가 존재하지 않거나 OFFICIAL + ACTIVE 가 아닌 경우 (ENG_001)
     * @since 2026-05-18
     */
    public LivePhotosResult.Ok findLiveTrashPhotos(final UUID raidId, final int classId, final int size) {
        final LivePhotosResult result = this.robotCollectionPort.fetchLivePhotos(raidId, classId, size);

        return switch (result) {
            case RobotCollectionLiveTrashPort.RaidNotFoundUpstream ignored -> {
                log.debug("live photos 조회 실패 — 레이드 미존재 또는 OFFICIAL+ACTIVE 아님 raidId={}", raidId);
                throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
            }
            case LivePhotosResult.Ok ok -> ok;
        };
    }
}
