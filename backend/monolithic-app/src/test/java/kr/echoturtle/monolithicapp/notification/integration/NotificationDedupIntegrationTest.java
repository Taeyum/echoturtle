package kr.echoturtle.monolithicapp.notification.integration;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationContractTestFixtures;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationIntegrationFixtures;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationIntegrationFixtures.RaidWithParticipantFixture;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationProducerTestFacade;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 알림 dedup 처리 통합 회귀를 검증한다.
 */
class NotificationDedupIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private NotificationProducerTestFacade producerTestFacade;

    @Autowired
    private NotificationIntegrationFixtures fixtures;

    @Autowired
    private NotificationContractTestFixtures contractFixtures;

    @Nested
    class Dual_call_dedup {

        @Test
        void createRaidEnd_calledTwice_producesExactlyOneRow() {
            final RaidWithParticipantFixture fixture =
                    fixtures.createActiveRaidWithVerifiedRegisteredParticipant();

            producerTestFacade.callCreateRaidEndTwice(
                    fixture.raidId(),
                    fixture.participantUserId()
            );

            final String expectedDedupKey = "RAID_END:" + fixture.raidId();
            final int rowCount = contractFixtures.countByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    expectedDedupKey
            );

            assertThat(rowCount)
                    .as("동일 (user_id, dedup_key) 두 번 호출 시 row는 정확히 1개여야 한다")
                    .isEqualTo(1);
        }
    }
}
