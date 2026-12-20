package library.job;

import library.service.ReservationCleanupService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ReservationCleanupJob {

    private final ReservationCleanupService reservationCleanupService;

    @Scheduled(cron = "0 0 2 * * ?")
    public void cleanupCancelledReservations() {
        reservationCleanupService.cleanupCancelledReservations();
    }
}
