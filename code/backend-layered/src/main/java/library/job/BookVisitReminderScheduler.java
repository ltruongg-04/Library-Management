package library.job;

import library.service.BookVisitReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BookVisitReminderScheduler {

    private final BookVisitReminderService bookVisitReminderService;

    @Scheduled(cron = "0 0 8 * * *")
    public void sendReminders() {
        bookVisitReminderService.sendReminders();
    }
}
