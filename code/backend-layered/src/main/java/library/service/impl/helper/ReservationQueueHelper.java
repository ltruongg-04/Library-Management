package library.service.impl.helper;

import library.entity.BookCopyEntity;
import library.entity.BookCopyStatus;
import library.entity.BookEntity;
import library.entity.ReservationEntity;
import library.entity.ReservationStatus;
import library.repository.BookCopyRepository;
import library.repository.ReservationRepository;
import library.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * QT-27: khi lượt giữ chỗ kết thúc mà người được giữ chỗ không nhận sách (hết hạn hoặc tự hủy),
 * bản sao Giữ chỗ được chuyển cho người kế tiếp trong hàng đợi, hoặc trở về Sẵn sàng nếu không còn ai chờ.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ReservationQueueHelper {

    /** Số ngày giữ bản sao cho người được thông báo (QT-27). */
    public static final int HOLD_DAYS = 3;

    private final ReservationRepository reservationRepository;
    private final BookCopyRepository bookCopyRepository;
    private final EmailService emailService;

    public void releaseReservedCopy(BookEntity book) {
        if (book == null) {
            return;
        }
        BookCopyEntity reservedCopy = bookCopyRepository.findFirstByBookIdAndStatus(book.getId(), BookCopyStatus.RESERVED);
        if (reservedCopy == null) {
            return;
        }
        Optional<ReservationEntity> next = reservationRepository.findFirstByBookIdAndStatusOrderByReservationDateAsc(
                book.getId(), ReservationStatus.PENDING);
        if (next.isEmpty()) {
            reservedCopy.release();
            bookCopyRepository.save(reservedCopy);
            log.info("Book '{}' is now AVAILABLE since no one else is waiting.", book.getTitle());
            return;
        }
        ReservationEntity nextRes = next.get();
        nextRes.notifyAvailable();
        reservationRepository.save(nextRes);
        log.info("Reassigned book '{}' to next reader {}", book.getTitle(), nextRes.getCustomer().getFullName());

        String toEmail = nextRes.getCustomer().getEmail() != null ? nextRes.getCustomer().getEmail()
                : (nextRes.getCustomer().getUser() != null ? nextRes.getCustomer().getUser().getEmail() : null);
        if (toEmail != null && !toEmail.isEmpty()) {
            emailService.sendReservationAvailableEmail(toEmail, nextRes.getCustomer().getFullName(), book.getTitle(),
                    LocalDate.now().plusDays(HOLD_DAYS));
        }
    }
}
