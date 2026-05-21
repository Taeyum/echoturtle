package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.engagement.application.TurtleExperienceService;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.event.ParticipationVerifiedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class ParticipationVerifiedNotifierTest {

    @Mock
    private ParticipationVerifiedNotificationSender participationVerifiedNotificationSender;

    @Mock
    private TurtleExperienceService turtleExperienceService;

    @InjectMocks
    private ParticipationVerifiedNotifier participationVerifiedNotifier;

    @Nested
    @DisplayName("onParticipationVerified")
    class OnParticipationVerified {

        @Test
        @DisplayName("REGISTERED 계정은 Sender를 통해 알림을 발송하고 경험치를 적립한다")
        void registered_sendsNotificationAndAwardsExperience() {
            final UUID participationId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final ParticipationVerifiedEvent event = new ParticipationVerifiedEvent(
                    participationId, raidId, userId, ActorState.REGISTERED, OffsetDateTime.now());

            participationVerifiedNotifier.onParticipationVerified(event);

            then(participationVerifiedNotificationSender).should().send(participationId, raidId, userId);
            then(turtleExperienceService).should().awardParticipationVerified(
                    participationId, raidId, userId, ActorState.REGISTERED);
        }

        @Test
        @DisplayName("GUEST 계정은 알림만 발송하고 경험치는 적립하지 않는다")
        void guest_sendsNotificationButSkipsExperience() {
            final UUID participationId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final ParticipationVerifiedEvent event = new ParticipationVerifiedEvent(
                    participationId, raidId, userId, ActorState.GUEST, OffsetDateTime.now());

            participationVerifiedNotifier.onParticipationVerified(event);

            then(participationVerifiedNotificationSender).should().send(participationId, raidId, userId);
            then(turtleExperienceService).should(never()).awardParticipationVerified(
                    participationId, raidId, userId, ActorState.GUEST);
        }

        @Test
        @DisplayName("Sender 예외 발생 시 경험치 적립은 계속 진행한다")
        void senderException_continuesExperienceAward() {
            final UUID participationId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final ParticipationVerifiedEvent event = new ParticipationVerifiedEvent(
                    participationId, raidId, userId, ActorState.REGISTERED, OffsetDateTime.now());
            willThrow(new RuntimeException("notification down"))
                    .given(participationVerifiedNotificationSender)
                    .send(participationId, raidId, userId);

            participationVerifiedNotifier.onParticipationVerified(event);

            then(turtleExperienceService).should().awardParticipationVerified(
                    participationId, raidId, userId, ActorState.REGISTERED);
        }
    }
}
