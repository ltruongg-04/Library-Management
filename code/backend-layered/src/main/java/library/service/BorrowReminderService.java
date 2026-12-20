package library.service;

public interface BorrowReminderService {
    void sendDueSoonReminders();
    void sendOverdueReminders();
}
