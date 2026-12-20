package library.job;

import library.service.OverdueBorrowOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * QT-22: phiếu chuyển sang Quá hạn ngay khi qua hạn trả, không đợi đến lúc trả sách.
 * Chạy lúc 00:05 mỗi ngày và một lần khi khởi động để bù cho thời gian máy chủ tắt.
 */
@Component
@RequiredArgsConstructor
public class OverdueBorrowOrderJob {

    private final OverdueBorrowOrderService overdueBorrowOrderService;

    @Scheduled(cron = "0 5 0 * * ?")
    @EventListener(ApplicationReadyEvent.class)
    public void markOverdueOrders() {
        overdueBorrowOrderService.markOverdueOrders();
    }
}
