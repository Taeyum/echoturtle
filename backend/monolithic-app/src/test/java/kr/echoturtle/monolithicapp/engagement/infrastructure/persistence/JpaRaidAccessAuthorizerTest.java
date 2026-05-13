package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link JpaRaidAccessAuthorizer} 단위 테스트.
 *
 * @since 2026-05
 */
@DisplayName("JpaRaidAccessAuthorizer 단위 테스트")
class JpaRaidAccessAuthorizerTest {

    private RaidRepository raidRepository;
    private ParticipationRepository participationRepository;
    private JpaRaidAccessAuthorizer authorizer;

    @BeforeEach
    void setUp() {
        this.raidRepository = mock(RaidRepository.class);
        this.participationRepository = mock(ParticipationRepository.class);
        this.authorizer = new JpaRaidAccessAuthorizer(this.raidRepository, this.participationRepository);
    }

    @Test
    @DisplayName("레이드 생성자는 참여 정보가 없어도 구독할 수 있다")
    void assertCanSubscribe_creatorAllowed() {
        final UUID userId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        given(this.raidRepository.existsByIdAndCreatorId(raidId, userId)).willReturn(true);

        this.authorizer.assertCanSubscribe(userId, raidId);

        verify(this.participationRepository, never()).existsByRaidIdAndUserIdAndStatusIn(
                eq(raidId), eq(userId), org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    @DisplayName("APPLIED 참여자는 구독할 수 있다")
    void assertCanSubscribe_appliedParticipantAllowed() {
        final UUID userId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        given(this.participationRepository.existsByRaidIdAndUserIdAndStatusIn(
                eq(raidId), eq(userId), eq(activeStatuses()))).willReturn(true);

        this.authorizer.assertCanSubscribe(userId, raidId);
    }

    @Test
    @DisplayName("CANCELLED 참여자만 존재하면 구독할 수 없다")
    void assertCanSubscribe_cancelledParticipantDenied() {
        final UUID userId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        given(this.participationRepository.existsByRaidIdAndUserIdAndStatusIn(
                eq(raidId), eq(userId), eq(activeStatuses()))).willReturn(false);

        assertAccessDenied(userId, raidId);
    }

    @Test
    @DisplayName("미참여자는 구독할 수 없다")
    void assertCanSubscribe_nonParticipantDenied() {
        final UUID userId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();

        assertAccessDenied(userId, raidId);
    }

    @Test
    @DisplayName("존재하지 않는 레이드는 구독할 수 없다")
    void assertCanSubscribe_unknownRaidDenied() {
        final UUID userId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        given(this.raidRepository.existsByIdAndCreatorId(raidId, userId)).willReturn(false);
        given(this.participationRepository.existsByRaidIdAndUserIdAndStatusIn(
                eq(raidId), eq(userId), eq(activeStatuses()))).willReturn(false);

        assertAccessDenied(userId, raidId);
    }

    private void assertAccessDenied(final UUID userId, final UUID raidId) {
        assertThatThrownBy(() -> this.authorizer.assertCanSubscribe(userId, raidId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(EngagementErrorCode.RAID_ACCESS_DENIED));
    }

    private static List<ParticipationStatus> activeStatuses() {
        return List.of(
                ParticipationStatus.APPLIED,
                ParticipationStatus.VERIFIED,
                ParticipationStatus.COMPLETED
        );
    }
}
