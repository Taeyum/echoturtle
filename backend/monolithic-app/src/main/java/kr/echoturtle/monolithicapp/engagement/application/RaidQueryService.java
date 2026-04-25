package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.Raid;

import java.util.Optional;
import java.util.UUID;

/**
 * 레이드 조회 전용 ACL(Anti-Corruption Layer) 인터페이스.
 *
 * <p>외부 도메인(chatmedia, robotcollection 등)이 engagement 내부 저장소(RaidRepository)를
 * 직접 참조하지 않도록 격리한다. 이 인터페이스를 통해서만 cross-domain 레이드 존재 여부를 확인한다.</p>
 *
 * <p>구현체는 {@code engagement} 패키지 내에 위치하며, 외부 도메인은 이 인터페이스에만 의존한다.
 * 의존성 방향: chatmedia/robotcollection → engagement.application.RaidQueryService (인터페이스만)</p>
 *
 * @since 2026-04-23
 */
public interface RaidQueryService {

    /**
     * 레이드 존재 여부를 확인한다.
     *
     * <p>채팅 메시지 전송 시 레이드 유효성 검증 등 단순 존재 확인 용도로 사용한다.</p>
     *
     * @param raidId 확인할 레이드 ID
     * @return 해당 ID의 레이드가 존재하면 {@code true}
     * @since 2026-04-23
     */
    boolean existsById(UUID raidId);

    /**
     * 레이드를 단건 조회한다 — 외부 도메인의 read-only 사용 한정.
     *
     * <p>조회 결과가 없으면 {@link Optional#empty()}를 반환한다.
     * 외부 도메인에서 레이드 상태·제목 등 읽기 전용 속성에 접근할 때 사용한다.</p>
     *
     * <p>후속 이슈 FU-014에서 RaidSummary record로 격상 예정 — 현재 {@link Raid} 엔티티를 직접
     * 반환하므로 ACL 정보 은닉 효과가 부분적이다.</p>
     *
     * @param raidId 조회할 레이드 ID
     * @return 레이드 Optional. 미존재 시 {@code Optional.empty()}
     * @since 2026-04-23
     */
    Optional<Raid> findById(UUID raidId);

    /**
     * 현재 진행 중인 레이드 수를 반환한다.
     *
     * <p>오늘의 수거 통계({@code today-stats}) 응답에서 {@code activeRaids} 필드 집계에 사용한다.</p>
     *
     * @return ACTIVE 상태 레이드 수. 0 이상의 정수
     * @since 2026-04-26
     */
    int countActiveRaids();
}
