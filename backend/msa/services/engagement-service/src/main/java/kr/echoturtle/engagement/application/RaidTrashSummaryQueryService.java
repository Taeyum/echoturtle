package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.domain.RaidTrashSummary;
import kr.echoturtle.engagement.infrastructure.persistence.RaidTrashSummaryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 레이드 쓰레기 종류 집계 조회 서비스.
 *
 * <p>raid 별 trash_type 집계 도메인 목록을 반환하며, DTO 변환은 api 계층이 담당한다.
 * 집계 행이 없는 raid 의 경우 빈 리스트를 반환한다.</p>
 *
 * @since 2026-05-13
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RaidTrashSummaryQueryService {

    private final RaidTrashSummaryRepository raidTrashSummaryRepository;

    /**
     * 레이드 ID 로 쓰레기 종류 집계 도메인 목록을 반환한다.
     *
     * <p>집계 행이 없는 경우 빈 리스트이다.</p>
     *
     * @param raidId 레이드 ID
     * @return 레이드 쓰레기 종류 집계 도메인 목록
     * @since 2026-05-13
     */
    public List<RaidTrashSummary> findByRaidId(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        return this.raidTrashSummaryRepository.findByRaidIdOrderByTrashTypeAsc(raidId);
    }
}
