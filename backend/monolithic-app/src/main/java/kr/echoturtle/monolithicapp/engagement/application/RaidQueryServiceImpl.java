package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * {@link RaidQueryService} 구현체 — RaidRepository를 위임하여 read-only 조회를 제공한다.
 *
 * <p>외부 도메인(chatmedia, robotcollection)이 engagement.infrastructure에 직접 의존하는 것을
 * 방지하기 위해 ACL 패턴으로 도입하였다. 모든 메서드는 readOnly 트랜잭션으로 실행된다.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RaidQueryServiceImpl implements RaidQueryService {

    private final RaidRepository raidRepository;

    /**
     * 레이드 존재 여부를 확인한다.
     *
     * @param raidId 확인할 레이드 ID
     * @return 해당 ID의 레이드가 존재하면 {@code true}
     * @since 2026-04-23
     */
    @Override
    public boolean existsById(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        return this.raidRepository.existsById(raidId);
    }

    /**
     * 레이드를 단건 조회한다.
     *
     * @param raidId 조회할 레이드 ID
     * @return 레이드 Optional. 미존재 시 {@code Optional.empty()}
     * @since 2026-04-23
     */
    @Override
    public Optional<Raid> findById(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        return this.raidRepository.findById(raidId);
    }

    /**
     * 현재 진행 중인 레이드 수를 반환한다.
     *
     * @return ACTIVE 상태 레이드 수. 0 이상의 정수
     * @since 2026-04-26
     */
    @Override
    public int countActiveRaids() {
        return (int) this.raidRepository.countByStatus(RaidStatus.ACTIVE);
    }
}
