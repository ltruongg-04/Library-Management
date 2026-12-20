package library.service.impl.helper;

import library.entity.AssistantEntity;
import library.entity.BookCopyEntity;
import library.entity.BookCopyStatus;
import library.entity.BookReturnDetailEntity;
import library.entity.BookReturnEntity;
import library.entity.BorrowOrderDetailEntity;
import library.entity.BorrowOrderDetailStatus;
import library.entity.BorrowOrderEntity;
import library.entity.BorrowOrderStatus;
import library.entity.ConditionStatus;
import library.entity.FineEntity;
import library.entity.FineStatus;
import library.repository.BookCopyRepository;
import library.repository.BorrowOrderDetailRepository;
import library.repository.BorrowOrderRepository;
import library.repository.FineRepository;
import library.repository.ReservationRepository;
import library.entity.ReservationEntity;
import library.entity.ReservationStatus;
import library.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class BookReturnPaymentHelper {

    private final FineRepository fineRepository;
    private final BorrowOrderDetailRepository borrowOrderDetailRepository;
    private final BookCopyRepository bookCopyRepository;
    private final BorrowOrderRepository borrowOrderRepository;
    private final ReservationRepository reservationRepository;
    private final EmailService emailService;

    /** Số ngày giữ bản sao cho người được thông báo (QT-27). */
    public static final int RESERVATION_HOLD_DAYS = 3;

    public void applyImmediateReturnStatuses(BorrowOrderEntity borrowOrder, List<BookReturnDetailEntity> returnDetails, List<BookCopyEntity> copiesToUpdate, List<BorrowOrderDetailEntity> detailsToUpdate) {
        for (int i = 0; i < returnDetails.size(); i++) {
            BookReturnDetailEntity rd = returnDetails.get(i);
            BookCopyEntity bc = copiesToUpdate.get(i);
            BorrowOrderDetailEntity od = detailsToUpdate.get(i);

            applyCopyStatusAfterReturn(bc, od, rd.getConditionStatus());
        }

        borrowOrder.updateReturnProgress();
        borrowOrderRepository.save(borrowOrder);
    }

    /**
     * Cập nhật trạng thái bản sao và dòng chi tiết phiếu sau khi nhận trả (QT-21, QT-26, Bảng 2.9):
     * bình thường → Sẵn sàng, hoặc Giữ chỗ nếu có người đang đặt giữ; hư hỏng → Hư hỏng; mất → Mất.
     */
    public void applyCopyStatusAfterReturn(BookCopyEntity bc, BorrowOrderDetailEntity od, ConditionStatus condition) {
        od.markReturned(condition);
        if (condition == ConditionStatus.DAMAGED || condition == ConditionStatus.LOST) {
            bc.markReturnedAs(condition);
        } else {
            assignToNextReservationOrMakeAvailable(bc);
        }
        borrowOrderDetailRepository.save(od);
        bookCopyRepository.save(bc);
    }

    private void assignToNextReservationOrMakeAvailable(BookCopyEntity bc) {
        Optional<ReservationEntity> nextReservation = bc.getBook() == null ? Optional.empty()
                : reservationRepository.findFirstByBookIdAndStatusOrderByReservationDateAsc(
                        bc.getBook().getId(), ReservationStatus.PENDING);
        if (nextReservation.isEmpty()) {
            bc.release();
            return;
        }

        bc.markReserved();
        ReservationEntity reservation = nextReservation.get();
        reservation.notifyAvailable();
        reservationRepository.save(reservation);

        if (reservation.getCustomer() == null) {
            return;
        }
        String fullName = reservation.getCustomer().getFullName();
        String toEmail = reservation.getCustomer().getUser() != null && reservation.getCustomer().getUser().getEmail() != null
                ? reservation.getCustomer().getUser().getEmail()
                : reservation.getCustomer().getEmail();
        if (toEmail != null && !toEmail.isEmpty()) {
            emailService.sendReservationAvailableEmail(toEmail, fullName, bc.getBook().getTitle(),
                    LocalDate.now().plusDays(RESERVATION_HOLD_DAYS));
        }
    }

    public FineEntity createFineRecord(BigDecimal totalFineAmount, BorrowOrderEntity borrowOrder, BookReturnEntity bookReturn, boolean requiresPayment, AssistantEntity assistant) {
        if (totalFineAmount.compareTo(BigDecimal.ZERO) > 0) {
            FineEntity fine = FineEntity.builder()
                    .customer(borrowOrder.getCustomer())
                    .bookReturn(bookReturn)
                    .amount(totalFineAmount)
                    .status(requiresPayment ? FineStatus.UNPAID : FineStatus.PAID)
                    .processedBy(assistant)
                    .build();
            return fineRepository.save(fine);
        }
        return null;
    }

    public BigDecimal calculateAmountToPayForReturn(BookReturnEntity bookReturn) {
        BigDecimal thisReturnRentalFee = BigDecimal.ZERO;
        BigDecimal thisReturnDeposit = BigDecimal.ZERO;
        BorrowOrderEntity order = bookReturn.getBorrowOrder();

        if (bookReturn.getDetails() != null) {
            for (BookReturnDetailEntity detail : bookReturn.getDetails()) {
                for (BorrowOrderDetailEntity od : order.getOrderDetails()) {
                    if (od.getBookCopy().getId().equals(detail.getBookCopy().getId())) {
                        thisReturnRentalFee = thisReturnRentalFee
                                .add(od.getRentalFee() != null ? od.getRentalFee() : BigDecimal.ZERO)
                                .add(od.extensionFeeOrZero());
                        thisReturnDeposit = thisReturnDeposit.add(od.getDepositPrice() != null ? od.getDepositPrice() : BigDecimal.ZERO);
                        break;
                    }
                }
            }
        }
        BigDecimal fineAmt = bookReturn.getTotalFineAmount() != null ? bookReturn.getTotalFineAmount() : BigDecimal.ZERO;
        return thisReturnRentalFee.add(fineAmt).subtract(thisReturnDeposit);
    }
}
