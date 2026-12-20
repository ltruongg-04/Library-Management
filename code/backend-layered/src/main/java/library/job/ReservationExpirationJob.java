package library.job;

import library.service.ReservationExpirationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ReservationExpirationJob {

    private final ReservationExpirationService reservationExpirationService;

    @Scheduled(cron = "0 0 1 * * ?")
    public void expireNotifiedReservations() {
        reservationExpirationService.expireNotifiedReservations();
    }
}
