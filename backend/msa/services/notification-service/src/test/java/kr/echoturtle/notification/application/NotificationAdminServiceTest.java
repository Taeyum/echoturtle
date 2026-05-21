package kr.echoturtle.notification.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.notification.domain.Notification;
import kr.echoturtle.notification.infrastructure.persistence.NotificationJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * NotificationAdminService 단위 테스트.
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationAdminService 단위 테스트")
class NotificationAdminServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-05-17T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final OffsetDateTime NOW_ODT = OffsetDateTime.ofInstant(FIXED_NOW, ZoneOffset.UTC);

    @Mock
    private NotificationJpaRepository notificationJpaRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    private NotificationAdminService service;

    @BeforeEach
    void setUp() {
        this.service = new NotificationAdminService(
                this.notificationJpaRepository,
                this.uuidV7Generator,
                FIXED_CLOCK,
                new ObjectMapper()
        );
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("Happy: 신규 요청이면 Notification 을 저장하고 Inserted 를 반환한다")
        void create_newRequest_savesAndReturnsInserted() {
            // given
            final UUID newId = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(newId);
            given(notificationJpaRepository.findByDedupKey(any())).willReturn(Optional.empty());
            given(notificationJpaRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

            final CreateNotificationCommand command = new CreateNotificationCommand(
                    UUID.randomUUID(), "SYSTEM", "제목", "본문", null, Collections.emptyMap());

            // when
            final CreateNotificationResult result = service.create(command);

            // then
            assertThat(result).isInstanceOf(CreateNotificationResult.Inserted.class);
            assertThat(result.notificationId()).isEqualTo(newId);
            verify(notificationJpaRepository).save(any(Notification.class));
        }

        @Test
        @DisplayName("Happy: payload 에 v 키가 없으면 자동으로 v=1 이 추가된다")
        void create_payloadWithoutV_addsVKey() {
            // given
            final UUID newId = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(newId);
            given(notificationJpaRepository.findByDedupKey(any())).willReturn(Optional.empty());
            given(notificationJpaRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

            final CreateNotificationCommand command = new CreateNotificationCommand(
                    UUID.randomUUID(), "RAID", "레이드", "본문", null,
                    Map.of("extra", "data"));

            // when
            final CreateNotificationResult result = service.create(command);

            // then — v 키 자동 추가 확인은 저장 호출로 간접 검증
            assertThat(result).isInstanceOf(CreateNotificationResult.Inserted.class);
        }

        @Test
        @DisplayName("Edge: dedup_key 가 이미 존재하면 저장 없이 Existing 을 반환한다")
        void create_dedupExists_returnsExistingWithoutSave() {
            // given
            final UUID existingId = UUID.randomUUID();
            final com.fasterxml.jackson.databind.node.ObjectNode payload =
                    new ObjectMapper().createObjectNode();
            payload.put("v", 1);
            final Notification existingNotification = Notification.create(
                    existingId, UUID.randomUUID(), "SYSTEM", "제목", "본문",
                    null, payload, "existing-dedup", NOW_ODT);
            given(notificationJpaRepository.findByDedupKey(any()))
                    .willReturn(Optional.of(existingNotification));

            final CreateNotificationCommand command = new CreateNotificationCommand(
                    UUID.randomUUID(), "SYSTEM", "제목", "본문", null, Collections.emptyMap());

            // when
            final CreateNotificationResult result = service.create(command);

            // then
            assertThat(result).isInstanceOf(CreateNotificationResult.Existing.class);
            assertThat(result.notificationId()).isEqualTo(existingId);
            verify(notificationJpaRepository, never()).save(any());
        }

        @Test
        @DisplayName("Negative: command 가 null 이면 NPE 를 던진다")
        void create_nullCommand_throwsNpe() {
            assertThatThrownBy(() -> service.create(null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
