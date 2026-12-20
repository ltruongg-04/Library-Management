package library.job;

import library.service.BorrowReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tác vụ định kỳ ở mục 2.2.5: gửi email nhắc độc giả khi sách sắp đến hạn hoặc đã quá hạn.
 */
@Component
@RequiredArgsConstructor
public class EmailNotificationJob {

    private final BorrowReminderService borrowReminderService;

    @Scheduled(cron = "0 0 8 * * ?")
    public void sendDueSoonReminders() {
        borrowReminderService.sendDueSoonReminders();
    }

    @Scheduled(cron = "0 0 8 * * ?")
    public void sendOverdueReminders() {
        borrowReminderService.sendOverdueReminders();
    }
}
