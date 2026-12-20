package library.job;

import java.util.concurrent.TimeUnit;
import library.service.BorrowOrderExpirationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Phiếu PENDING đang giữ một bản sao sách: nếu không ai thanh toán hay duyệt thì sách bị khóa vĩnh viễn.
 * Mỗi phiếu chạy trong transaction riêng để một phiếu lỗi không làm hỏng cả lượt.
 */
@Component
@RequiredArgsConstructor
public class PendingBorrowOrderExpirationJob {

    private final BorrowOrderExpirationService borrowOrderExpirationService;

    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
    public void cancelUnpaidVnPayOrders() {
        borrowOrderExpirationService.cancelUnpaidVnPayOrders();
    }

    @Scheduled(cron = "0 45 1 * * ?")
    public void cancelUnapprovedOrders() {
        borrowOrderExpirationService.cancelUnapprovedOrders();
    }
}
