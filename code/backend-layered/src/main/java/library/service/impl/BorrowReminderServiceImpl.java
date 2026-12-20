package library.service.impl;

import library.entity.BorrowOrderDetailStatus;
import library.entity.BorrowOrderEntity;
import library.entity.BorrowOrderStatus;
import library.repository.BorrowOrderRepository;
import library.service.EmailService;
import library.service.FeeCalculatorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import library.service.BorrowReminderService;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Tác vụ định kỳ ở mục 2.2.5: gửi email nhắc độc giả khi sách sắp đến hạn hoặc đã quá hạn.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowReminderServiceImpl implements BorrowReminderService {

    /** Nhắc trước hạn trả 1 ngày, khớp với "ngày nhắc" hiển thị trên chi tiết phiếu. */
    public static final int DUE_SOON_DAYS_BEFORE = 1;

    private static final Set<BorrowOrderStatus> ACTIVE_STATUSES =
            EnumSet.of(BorrowOrderStatus.BORROWED, BorrowOrderStatus.OVERDUE, BorrowOrderStatus.PARTIALLY_RETURNED,
                    BorrowOrderStatus.PENDING_RENEWAL);

    private final BorrowOrderRepository borrowOrderRepository;
    private final EmailService emailService;
    private final FeeCalculatorService feeCalculatorService;

    /**
     * 8:00 mỗi ngày: nhắc các phiếu có hạn trả vào ngày mai.
     */
    @Override
    @Transactional(readOnly = true)
    public void sendDueSoonReminders() {
        LocalDate dueDate = LocalDate.now().plusDays(DUE_SOON_DAYS_BEFORE);
        int count = 0;
        for (BorrowOrderEntity order : borrowOrderRepository.findByStatusInAndDueDate(ACTIVE_STATUSES, dueDate)) {
            String toEmail = recipientEmail(order);
            List<String> books = unreturnedBookTitles(order);
            if (toEmail == null || books.isEmpty()) {
                continue;
            }
            emailService.sendDueSoonReminderEmail(toEmail, order.getCustomer().getFullName(), order.getOrderCode(),
                    books, order.getDueDate(), finePerDayText());
            count++;
        }
        log.info("Due-soon reminders job finished. Sent {} emails.", count);
    }

    /**
     * 8:00 mỗi ngày: nhắc các phiếu đã quá hạn trả.
     */
    @Override
    @Transactional(readOnly = true)
    public void sendOverdueReminders() {
        int count = 0;
        for (BorrowOrderEntity order : borrowOrderRepository.findByStatusInAndDueDateBefore(ACTIVE_STATUSES, LocalDate.now())) {
            String toEmail = recipientEmail(order);
            List<String> books = unreturnedBookTitles(order);
            if (toEmail == null || books.isEmpty()) {
                continue;
            }
            emailService.sendOverdueReminderEmail(toEmail, order.getCustomer().getFullName(), order.getOrderCode(),
                    books, order.getDueDate(), finePerDayText());
            count++;
        }
        log.info("Overdue reminders job finished. Sent {} emails.", count);
    }

    /** Ưu tiên email của tài khoản, nếu không có thì lấy email trong hồ sơ độc giả. */
    private String recipientEmail(BorrowOrderEntity order) {
        if (order.getCustomer() == null) {
            return null;
        }
        String email = order.getCustomer().getUser() != null && order.getCustomer().getUser().getEmail() != null
                ? order.getCustomer().getUser().getEmail()
                : order.getCustomer().getEmail();
        return email == null || email.isBlank() ? null : email;
    }

    /** Chỉ những cuốn còn đang mượn; cuốn đã trả ở các lần trả từng phần trước không được liệt kê. */
    private List<String> unreturnedBookTitles(BorrowOrderEntity order) {
        return order.getOrderDetails().stream()
                .filter(detail -> detail.getStatus() == BorrowOrderDetailStatus.BORROWING)
                .map(detail -> detail.getBookCopy().getBook().getTitle())
                .toList();
    }

    private String finePerDayText() {
        BigDecimal fine = feeCalculatorService.getActivePolicy().getOverdueFinePerDay();
        return NumberFormat.getNumberInstance(Locale.US).format(fine != null ? fine : new BigDecimal("10000"));
    }
}
