package kr.echoturtle.monolithicapp.engagement.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class RaidStartReminderScheduler {

    private final RaidStartReminderService raidStartReminderService;
    private final Clock systemClock;

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void sendRaidStartReminders() {
        final long sentCount = this.raidStartReminderService.sendDueReminders(OffsetDateTime.now(this.systemClock));
        if (sentCount > 0) {
            log.info("raid start reminders sent: {}", sentCount);
        }
    }
}
