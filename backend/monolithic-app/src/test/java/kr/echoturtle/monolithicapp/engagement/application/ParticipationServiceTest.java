package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.MyParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class ParticipationServiceTest {

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private UserService userService;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private TransactionTemplate transactionTemplate;

    @InjectMocks
    private ParticipationService participationService;

    @Test
    @DisplayName("내 참여 이력은 레이드 정보를 배치 조회로 조합한다")
    void findMyParticipations_usesBatchRaidLookup() {
        final UUID userId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        final Participation participation = Participation.builder()
                .id(UUID.randomUUID())
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.OFFICIAL)
                .title("공식 레이드")
                .scheduledAt(OffsetDateTime.parse("2026-04-25T10:00:00Z"))
                .build();
        given(this.participationRepository.findByUserId(userId, PageRequest.of(0, 20)))
                .willReturn(new PageImpl<>(List.of(participation), PageRequest.of(0, 20), 1));
        given(this.raidRepository.findAllById(List.of(raidId))).willReturn(List.of(raid));

        final PageResponse<MyParticipationResponse> response =
                this.participationService.findMyParticipations(userId, null, PageRequest.of(0, 20));

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).raid().raidId()).isEqualTo(raidId);
        then(this.raidRepository).should().findAllById(anyIterable());
    }
}
