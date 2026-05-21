package kr.echoturtle.monolithicapp.notification.integration;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationIntegrationFixtures;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationIntegrationFixtures.RaidWithParticipantFixture;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationTestQueries;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 알림 producer facade의 트랜잭션 롤백 의미론을 검증하는 통합 테스트.
 *
 * <p>test-only facade {@link TestDomainServiceFacade}를 사용하여
 * 알림 생성 후 의도적 예외 발생 시 알림 row가 롤백되는지 확인한다.</p>
 *
 * @since 2026-04-28
 */
class NotificationProducerRollbackTest extends AbstractIntegrationTest {

    @Autowired
    private TestDomainServiceFacade testFacade;

    @Autowired
    private NotificationProducerPort notificationProducerPort;

    @Autowired
    private NotificationIntegrationFixtures fixtures;

    @Autowired
    private NotificationTestQueries notificationTestQueries;

    @Autowired
    private UuidV7Generator uuidV7Generator;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Nested
    @DisplayName("트랜잭션 롤백 시 알림 row 동반 롤백")
    class RollbackSemantics {

        @Test
        @DisplayName("producer 호출 후 예외 발생 시 알림 row가 생성되지 않는다")
        void createRaidEnd_thenThrow_notificationRolledBack() {
            // given
            final RaidWithParticipantFixture fixture =
                    fixtures.createActiveRaidWithVerifiedRegisteredParticipant();

            // when: 알림 생성 후 의도적 예외
            assertThatThrownBy(() ->
                    testFacade.createRaidEndAndThrow(fixture.raidId(), fixture.participantUserId())
            ).isInstanceOf(RuntimeException.class);

            // then: 알림 row가 없어야 한다
            final boolean exists = notificationTestQueries.existsByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    "RAID_END:" + fixture.raidId()
            );
            assertThat(exists)
                    .as("트랜잭션 롤백 시 알림 row가 존재하지 않아야 한다")
                    .isFalse();
        }

        @Test
        @DisplayName("producer 호출 후 예외 발생 시 포인트 적립 알림 row가 생성되지 않는다")
        void createPointsEarned_thenThrow_notificationRolledBack() {
            // given
            final RaidWithParticipantFixture fixture =
                    fixtures.createActiveRaidWithVerifiedRegisteredParticipant();
            final int earnedPoints = 5;

            // when
            assertThatThrownBy(() ->
                    testFacade.createPointsEarnedAndThrow(
                            fixture.raidId(), fixture.participantUserId(), earnedPoints)
            ).isInstanceOf(RuntimeException.class);

            // then
            final boolean exists = notificationTestQueries.existsByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    "POINTS_EARNED:PARTICIPATION_APPLIED:" + fixture.raidId()
            );
            assertThat(exists)
                    .as("트랜잭션 롤백 시 포인트 적립 알림 row가 존재하지 않아야 한다")
                    .isFalse();
        }
    }

    @Nested
    @DisplayName("MANDATORY 전파 위반 시 즉시 예외")
    class MandatoryViolation {

        @Test
        @DisplayName("활성 트랜잭션 없이 createRaidEnd 호출 시 IllegalTransactionStateException이 발생한다")
        void createRaidEnd_withoutTransaction_throwsIllegalTransactionStateException() {
            // given
            final java.util.UUID raidId = uuidV7Generator.next();
            final java.util.UUID userId = uuidV7Generator.next();

            // when & then: 트랜잭션 밖에서 호출 — MANDATORY 위반
            assertThatThrownBy(() -> notificationProducerPort.createRaidEnd(raidId, userId))
                    .isInstanceOf(IllegalTransactionStateException.class);
        }

        @Test
        @DisplayName("활성 트랜잭션 없이 createPointsEarned 호출 시 IllegalTransactionStateException이 발생한다")
        void createPointsEarned_withoutTransaction_throwsIllegalTransactionStateException() {
            // given
            final java.util.UUID raidId = uuidV7Generator.next();
            final java.util.UUID userId = uuidV7Generator.next();

            // when & then
            assertThatThrownBy(() ->
                    notificationProducerPort.createPointsEarned(raidId, userId, 100, "PARTICIPATION_APPLIED"))
                    .isInstanceOf(IllegalTransactionStateException.class);
        }
    }

    /**
     * 알림 생성 후 의도적으로 예외를 발생시켜 롤백 시나리오를 검증하는 test-only facade.
     *
     * <p>실제 도메인 서비스를 흉내내어 {@code @Transactional} 안에서 producer를 호출한 뒤
     * 예외를 던진다. 이를 통해 알림 row가 같은 트랜잭션 안에서 관리됨을 검증한다.</p>
     *
     * @since 2026-04-28
     */
    @Component
    @RequiredArgsConstructor
    static class TestDomainServiceFacade {

        private final NotificationProducerPort notificationProducerPort;

        /**
         * 레이드 종료 알림을 생성한 후 의도적으로 예외를 발생시켜 롤백을 유도한다.
         *
         * @param raidId  레이드 ID
         * @param userId  사용자 ID
         * @since 2026-04-28
         */
        @Transactional
        public void createRaidEndAndThrow(final java.util.UUID raidId, final java.util.UUID userId) {
            this.notificationProducerPort.createRaidEnd(raidId, userId);
            throw new RuntimeException("의도적 롤백 유도");
        }

        /**
         * 포인트 적립 알림을 생성한 후 의도적으로 예외를 발생시켜 롤백을 유도한다.
         *
         * @param raidId       레이드 ID
         * @param userId       사용자 ID
         * @param earnedPoints 적립 포인트
         * @since 2026-04-28
         */
        @Transactional
        public void createPointsEarnedAndThrow(
                final java.util.UUID raidId, final java.util.UUID userId, final int earnedPoints) {
            this.notificationProducerPort.createPointsEarned(raidId, userId, earnedPoints, "PARTICIPATION_APPLIED");
            throw new RuntimeException("의도적 롤백 유도");
        }
    }
}
