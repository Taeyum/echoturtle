package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.application.dto.NotificationCreateCommand;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationCreateResult;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidNotificationCreateRequestException;
import kr.echoturtle.monolithicapp.notification.application.port.CreateInAppCommand;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationCommandPort;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationId;
import kr.echoturtle.monolithicapp.notification.domain.NotificationType;
import kr.echoturtle.monolithicapp.user.application.AdminAuthorizationGuard;
import kr.echoturtle.monolithicapp.user.application.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

/**
 * {@link NotificationAdminService} 단위 테스트.
 *
 * @since 2026-05-07
 */
@ExtendWith(MockitoExtension.class)
class NotificationAdminServiceTest {

    private static final UUID REQUESTER_ID = UUID.fromString("10000000-0000-0000-0000-000000000221");
    private static final UUID TARGET_USER_ID = UUID.fromString("20000000-0000-0000-0000-000000000221");
    private static final UUID NOTIFICATION_ID = UUID.fromString("30000000-0000-0000-0000-000000000221");

    @Mock
    private AdminAuthorizationGuard adminAuthorizationGuard;

    @Mock
    private UserService userService;

    @Mock
    private NotificationCommandPort notificationCommandPort;

    private NotificationAdminService sut;

    @BeforeEach
    void setUp() {
        this.sut = new NotificationAdminService(
                this.adminAuthorizationGuard,
                this.userService,
                this.notificationCommandPort
        );
    }

    @Test
    @DisplayName("정상 요청이면 command port를 호출하고 생성 ID를 반환한다")
    void create_validCommand_returnsCreatedResult() {
        given(this.notificationCommandPort.createInApp(any()))
                .willReturn(Optional.of(new NotificationId(NOTIFICATION_ID)));

        final NotificationCreateCommand command = validCommand(" raid_end ");
        final NotificationCreateResult result = this.sut.create(REQUESTER_ID, command);

        assertThat(result.created()).isTrue();
        assertThat(result.notificationId()).isEqualTo(NOTIFICATION_ID);

        final ArgumentCaptor<CreateInAppCommand> captor = ArgumentCaptor.forClass(CreateInAppCommand.class);
        then(this.notificationCommandPort).should().createInApp(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(NotificationType.RAID_END);
        assertThat(captor.getValue().payload()).containsEntry("raidId", "raid-1");
    }

    @Test
    @DisplayName("dedup 충돌로 생성이 생략되면 created=false를 반환한다")
    void create_duplicate_returnsCreatedFalse() {
        given(this.notificationCommandPort.createInApp(any()))
                .willReturn(Optional.empty());

        final NotificationCreateResult result = this.sut.create(REQUESTER_ID, validCommand("RAID_END"));

        assertThat(result.created()).isFalse();
        assertThat(result.notificationId()).isNull();
    }

    @Test
    @DisplayName("지원하지 않는 type이면 NOTIF_005 예외를 던진다")
    void create_invalidType_throwsInvalidCreateRequest() {
        final NotificationCreateCommand command = validCommand("UNKNOWN_TYPE");

        assertThatThrownBy(() -> this.sut.create(REQUESTER_ID, command))
                .isInstanceOf(InvalidNotificationCreateRequestException.class);

        then(this.notificationCommandPort).should(never()).createInApp(any());
    }

    @Test
    @DisplayName("payload 예약어 위반은 NOTIF_005 예외로 변환한다")
    void create_reservedPayloadKey_throwsInvalidCreateRequest() {
        given(this.notificationCommandPort.createInApp(any()))
                .willThrow(new IllegalArgumentException("payload must not contain reserved key 'v'"));

        assertThatThrownBy(() -> this.sut.create(REQUESTER_ID, validCommand("RAID_END")))
                .isInstanceOf(InvalidNotificationCreateRequestException.class);
    }

    private static NotificationCreateCommand validCommand(final String type) {
        return new NotificationCreateCommand(
                TARGET_USER_ID,
                type,
                "레이드가 종료됐어요",
                "참여한 레이드가 종료되었습니다.",
                "/raid/raid-1",
                Map.of("raidId", "raid-1")
        );
    }
}
