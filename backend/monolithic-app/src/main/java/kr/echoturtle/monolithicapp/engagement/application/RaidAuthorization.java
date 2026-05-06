package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;

/**
 * 레이드 호스트 관리 권한을 평가하는 정책 빈이다.
 *
 * <p>본 빈은 DB 를 조회하지 않는 순수 정책 함수만 제공한다. 설계 의도:</p>
 * <ul>
 *   <li>{@link #canManage(Raid, RaidActor)}은 service 가 이미 로드한 {@link Raid}를 받아
 *       정책만 평가한다. raid 조회는 service 트랜잭션 안에서 1회만 수행되므로 이중 SELECT 가
 *       발생하지 않는다.</li>
 *   <li>raid 미존재는 service 의 {@code findById} 결과 → 404, 정책 위반은 본 빈 결과 → 403
 *       으로 자연스럽게 분리된다.</li>
 *   <li>OFFICIAL 레이드는 creator 일치 또는 {@code ROLE_ADMIN}/{@code ROLE_SUPER_ADMIN}/
 *       {@code ROLE_RAID_MANAGER} 보유 시 허용. CITIZEN 은 creator 만 허용한다.</li>
 * </ul>
 *
 * <p>SpEL 전용 인증 가드는 controller adapter 계층에서 수행해야 하므로
 * {@link kr.echoturtle.monolithicapp.engagement.api.RaidActorResolver#isAuthenticatedNonGuest(org.springframework.security.core.Authentication)}
 * 으로 이관하였다.</p>
 *
 * @since 2026-04-30
 */
@Component("raidAuthorization")
public class RaidAuthorization {

    private static final Set<String> RAID_MANAGE_ROLES =
            Set.of("ROLE_ADMIN", "ROLE_SUPER_ADMIN", "ROLE_RAID_MANAGER");

    /**
     * service 가 이미 로드한 레이드에 대한 호스트 관리 권한을 평가한다.
     *
     * <p>본 메서드는 DB 를 조회하지 않는다. 호출자(service) 가 트랜잭션 안에서 raid 를
     * 1회 조회한 직후 본 메서드로 정책만 평가하도록 설계되었다.</p>
     *
     * <p>CITIZEN raid: creator 만 허용. OFFICIAL raid: creator 또는
     * {@code ROLE_ADMIN}/{@code ROLE_SUPER_ADMIN}/{@code ROLE_RAID_MANAGER} 보유 시 허용.</p>
     *
     * @param raid  이미 로드된 레이드 (non-null)
     * @param actor controller adapter 에서 변환한 RaidActor
     * @return 관리 가능 여부
     * @since 2026-04-30
     */
    public boolean canManage(final Raid raid, final RaidActor actor) {
        Objects.requireNonNull(raid, "raid must not be null");
        if (actor == null || actor.guest() || actor.userId() == null) {
            return false;
        }
        if (actor.userId().equals(raid.getCreatorId())) {
            return true;
        }
        if (raid.getRaidType() == RaidType.OFFICIAL) {
            return actor.roles().stream().anyMatch(RAID_MANAGE_ROLES::contains);
        }
        return false;
    }

    /**
     * 호스트 관리 권한을 검증하고 위반 시 {@link BusinessException}을 던진다.
     *
     * <p>service 의 정책 단일 진입점. service 코드는 본 메서드만 호출하면 되며
     * {@code actorId.equals(creatorId)} 같은 검증 코드를 자체적으로 가지지 않는다.</p>
     *
     * @param raid  이미 로드된 레이드 (non-null)
     * @param actor controller adapter 에서 변환한 RaidActor
     * @throws BusinessException 권한 없음 (ENG_003 FORBIDDEN)
     * @since 2026-04-30
     */
    public void requireManage(final Raid raid, final RaidActor actor) {
        if (!this.canManage(raid, actor)) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
    }
}
