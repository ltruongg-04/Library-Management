package library.job;

import library.service.GuestBorrowAutoCancelService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GuestBorrowAutoCancelJob {

    private final GuestBorrowAutoCancelService guestBorrowAutoCancelService;

    @Scheduled(cron = "0 30 1 * * ?")
    public void cancelExpiredGuestReadyOrders() {
        guestBorrowAutoCancelService.cancelExpiredGuestReadyOrders();
    }
}
