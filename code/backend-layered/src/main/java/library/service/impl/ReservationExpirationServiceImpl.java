package library.service.impl;

import library.entity.ReservationEntity;
import library.entity.ReservationStatus;
import library.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import library.service.ReservationExpirationService;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReservationExpirationServiceImpl implements ReservationExpirationService {

    private final ReservationRepository reservationRepository;
    private final library.service.impl.helper.ReservationQueueHelper reservationQueueHelper;

    /**
     * Chạy định kỳ vào 1:00 sáng mỗi ngày.
     * Tìm các Reservation có trạng thái NOTIFIED quá 3 ngày và hủy chúng.
     * Sau đó phân bổ cuốn sách RESERVED cho người tiếp theo (nếu có) hoặc chuyển thành AVAILABLE.
     */
    @Override
    @Transactional
    public void expireNotifiedReservations() {
        log.info("Starting scheduled job to expire NOTIFIED reservations older than 3 days...");

        LocalDateTime threeDaysAgo = LocalDateTime.now().minusDays(3);

        List<ReservationEntity> expiredReservations = reservationRepository.findByStatusAndNotifiedAtBefore(
                ReservationStatus.NOTIFIED,
                threeDaysAgo
        );

        for (ReservationEntity expiredRes : expiredReservations) {
            expiredRes.cancel();
            reservationRepository.save(expiredRes);
            log.info("Expired reservation for user {} on book '{}'", 
                    expiredRes.getCustomer().getFullName(), 
                    expiredRes.getBook().getTitle());

            reservationQueueHelper.releaseReservedCopy(expiredRes.getBook());
        }

        log.info("Finished expiring {} NOTIFIED reservations.", expiredReservations.size());
    }
}
