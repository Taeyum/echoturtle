package kr.echoturtle.monolithicapp.chatmedia.application;

import kr.echoturtle.monolithicapp.chatmedia.domain.ChatMessage;
import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.event.ChatMessageSentEvent;
import kr.echoturtle.monolithicapp.chatmedia.infrastructure.persistence.ChatMessageRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.application.RaidQueryService;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class ChatMessageServiceTest {

    @Mock
    private ChatMessageRepository chatMessageRepository;

    @Mock
    private RaidQueryService raidQueryService;

    @Mock
    private UserService userService;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ChatMessageService chatMessageService;

    @Test
    @DisplayName("대기 중인 레이드에도 채팅 메시지를 전송할 수 있다")
    void send_allowsScheduledRaid() {
        final UUID raidId = UUID.randomUUID();
        final UUID senderId = UUID.randomUUID();
        final UUID messageUuid = UUID.fromString("00000000-0000-7000-8000-000000000001");
        given(this.raidQueryService.findById(raidId)).willReturn(Optional.of(raid(RaidStatus.SCHEDULED)));
        given(this.userService.findById(senderId)).willReturn(user(senderId));
        given(this.uuidV7Generator.next()).willReturn(messageUuid);
        given(this.chatMessageRepository.save(any(ChatMessage.class))).willAnswer(invocation -> invocation.getArgument(0));

        final var response = this.chatMessageService.send(raidId, senderId, "대기 중 채팅");

        assertThat(response.raidId()).isEqualTo(raidId);
        assertThat(response.senderId()).isEqualTo(senderId);
        assertThat(response.senderNickname()).isEqualTo("테스터");
        assertThat(response.content()).isEqualTo("대기 중 채팅");
        then(this.chatMessageRepository).should().save(any(ChatMessage.class));
        then(this.eventPublisher).should().publishEvent(any(ChatMessageSentEvent.class));
    }

    @Test
    @DisplayName("완료된 레이드에는 채팅 메시지를 전송할 수 없다")
    void send_rejectsCompletedRaid() {
        final UUID raidId = UUID.randomUUID();
        final UUID senderId = UUID.randomUUID();
        given(this.raidQueryService.findById(raidId)).willReturn(Optional.of(raid(RaidStatus.COMPLETED)));

        assertThatThrownBy(() -> this.chatMessageService.send(raidId, senderId, "완료 후 채팅"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ChatErrorCode.CHAT_RAID_NOT_ACTIVE));
    }

    private static Raid raid(final RaidStatus status) {
        final OffsetDateTime now = OffsetDateTime.now();
        return Raid.builder()
                .id(UUID.randomUUID())
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(status)
                .title("테스트 레이드")
                .capacity(30)
                .scheduledAt(now.plusMinutes(10))
                .endAt(status == RaidStatus.COMPLETED ? now.minusHours(7) : now.plusHours(2))
                .build();
    }

    private static UserResponse user(final UUID senderId) {
        return new UserResponse(
                senderId,
                "REGISTERED",
                "USER",
                null,
                "tester@example.com",
                "테스터",
                null,
                null,
                null,
                null,
                OffsetDateTime.now()
        );
    }
}
