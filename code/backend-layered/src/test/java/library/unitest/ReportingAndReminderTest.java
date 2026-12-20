package library.unitest;

import library.entity.*;
import library.service.impl.BorrowReminderServiceImpl;
import library.repository.*;
import library.service.EmailService;
import library.service.FeeCalculatorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static library.unitest.QrBorrowReturnFlowTest.copy;
import static library.unitest.QrBorrowReturnFlowTest.detail;
import static library.unitest.QrBorrowReturnFlowTest.order;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Tác vụ nhắc hạn (mục 2.2.5) và số liệu thống kê doanh thu, trạng thái bản sao (CN-QT03).
 */
class ReportingAndReminderTest {

    // ------------------------------------------------------------------ Nhắc hạn trả

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Email nhắc hạn trả")
    class Reminders {
        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock EmailService emailService;
        @Mock FeeCalculatorService feeCalculatorService;
        @InjectMocks BorrowReminderServiceImpl job;

        private BorrowOrderEntity orderWithEmail(LocalDate dueDate) {
            BorrowOrderEntity o = order(9, BorrowOrderStatus.PARTIALLY_RETURNED, dueDate);
            o.getCustomer().setEmail("reader@lib.vn");
            BookCopyEntity returned = copy(1, "B1-AAAAAA", BookCopyStatus.AVAILABLE);
            returned.getBook().setTitle("Sách đã trả");
            BookCopyEntity borrowing = copy(2, "B2-BBBBBB", BookCopyStatus.BORROWED);
            borrowing.getBook().setTitle("Sách đang mượn");
            detail(o, returned, BorrowOrderDetailStatus.RETURNED);
            detail(o, borrowing, BorrowOrderDetailStatus.BORROWING);
            return o;
        }

        @Test
        @DisplayName("Nhắc trước hạn: phiếu đến hạn ngày mai nhận email, chỉ liệt kê cuốn còn đang mượn")
        void dueSoonReminderListsOnlyUnreturnedBooks() {
            LocalDate tomorrow = LocalDate.now().plusDays(1);
            when(feeCalculatorService.getActivePolicy())
                    .thenReturn(BorrowingPolicyEntity.builder().overdueFinePerDay(new BigDecimal("10000")).build());
            when(borrowOrderRepository.findByStatusInAndDueDate(anyCollection(), eq(tomorrow)))
                    .thenReturn(List.of(orderWithEmail(tomorrow)));

            job.sendDueSoonReminders();

            verify(emailService).sendDueSoonReminderEmail(eq("reader@lib.vn"), eq("Nguyễn Văn A"), eq("BO-TEST9"),
                    eq(List.of("Sách đang mượn")), eq(tomorrow), eq("10,000"));
        }

        @Test
        @DisplayName("Nhắc quá hạn: không liệt kê cuốn đã trả ở lần trả từng phần trước")
        void overdueReminderListsOnlyUnreturnedBooks() {
            LocalDate past = LocalDate.now().minusDays(3);
            when(feeCalculatorService.getActivePolicy())
                    .thenReturn(BorrowingPolicyEntity.builder().overdueFinePerDay(new BigDecimal("10000")).build());
            when(borrowOrderRepository.findByStatusInAndDueDateBefore(anyCollection(), any()))
                    .thenReturn(List.of(orderWithEmail(past)));

            job.sendOverdueReminders();

            verify(emailService).sendOverdueReminderEmail(eq("reader@lib.vn"), any(), eq("BO-TEST9"),
                    eq(List.of("Sách đang mượn")), eq(past), eq("10,000"));
        }

        @Test
        @DisplayName("Độc giả không có email thì bỏ qua, không lỗi")
        void readerWithoutEmailIsSkipped() {
            LocalDate tomorrow = LocalDate.now().plusDays(1);
            BorrowOrderEntity o = orderWithEmail(tomorrow);
            o.getCustomer().setEmail(null);
            when(feeCalculatorService.getActivePolicy()).thenReturn(BorrowingPolicyEntity.builder().build());
            when(borrowOrderRepository.findByStatusInAndDueDate(anyCollection(), eq(tomorrow))).thenReturn(List.of(o));

            job.sendDueSoonReminders();

            verifyNoInteractions(emailService);
        }
    }

    // ------------------------------------------------------------------ Thống kê (H2)

    @Nested
    @DataJpaTest(properties = {
            "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
            "spring.jpa.hibernate.ddl-auto=create-drop"
    })
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Số liệu thống kê doanh thu và trạng thái bản sao")
    class Statistics {
        @Autowired BookRepository bookRepository;
        @Autowired BookCopyRepository bookCopyRepository;
        @Autowired CustomerRepository customerRepository;
        @Autowired BorrowOrderRepository borrowOrderRepository;
        @Autowired BorrowOrderDetailRepository borrowOrderDetailRepository;
        @Autowired BookReturnRepository bookReturnRepository;

        @AfterEach
        void tearDown() {
            bookReturnRepository.deleteAll();
            borrowOrderDetailRepository.deleteAll();
            borrowOrderRepository.deleteAll();
            bookCopyRepository.deleteAll();
            bookRepository.deleteAll();
            customerRepository.deleteAll();
        }

        @Test
        @DisplayName("Doanh thu tháng = phí thuê + phí phạt của cuốn đã trả xong; lượt trả chờ thanh toán chưa được tính")
        void revenueCountsOnlyCompletedReturns() {
            BookEntity book = bookRepository.save(BookEntity.builder().title("Sách " + UUID.randomUUID()).build());
            BookCopyEntity paidCopy = saveCopy(book, BookCopyStatus.AVAILABLE);
            BookCopyEntity unpaidCopy = saveCopy(book, BookCopyStatus.BORROWED);
            CustomerEntity customer = customerRepository.save(CustomerEntity.builder().fullName("Độc giả").phone("0911111111").build());
            BorrowOrderEntity order = borrowOrderRepository.save(BorrowOrderEntity.builder()
                    .orderCode("BO-" + UUID.randomUUID().toString().substring(0, 8)).customer(customer)
                    .status(BorrowOrderStatus.PARTIALLY_RETURNED).build());
            saveDetail(order, paidCopy, BorrowOrderDetailStatus.RETURNED);      // đã trả xong
            saveDetail(order, unpaidCopy, BorrowOrderDetailStatus.BORROWING);   // trả rồi nhưng còn chờ thanh toán

            LocalDateTime returnedAt = LocalDateTime.of(2026, 11, 20, 10, 0);
            BookReturnEntity bookReturn = BookReturnEntity.builder()
                    .borrowOrder(order).returnDate(returnedAt).details(new ArrayList<>()).build();
            bookReturn.getDetails().add(BookReturnDetailEntity.builder()
                    .bookReturn(bookReturn).bookCopy(paidCopy).conditionStatus(ConditionStatus.NORMAL).fineAmount(new BigDecimal("20000")).build());
            bookReturn.getDetails().add(BookReturnDetailEntity.builder()
                    .bookReturn(bookReturn).bookCopy(unpaidCopy).conditionStatus(ConditionStatus.NORMAL).fineAmount(new BigDecimal("30000")).build());
            bookReturnRepository.save(bookReturn);

            List<Object[]> rows = bookReturnRepository.findMonthlyRevenue();

            assertThat(rows).hasSize(1);
            assertThat(((Number) rows.get(0)[0]).intValue()).isEqualTo(2026);
            assertThat(((Number) rows.get(0)[1]).intValue()).isEqualTo(11);
            // Phí thuê 10.000 + phạt 20.000 của cuốn đã trả xong; cuốn còn chờ thanh toán không được tính
            assertThat(new BigDecimal(rows.get(0)[2].toString())).isEqualByComparingTo("30000");
        }

        @Test
        @DisplayName("Đếm bản sao theo từng trạng thái của Bảng 2.9")
        void copiesAreCountedByStatus() {
            BookEntity book = bookRepository.save(BookEntity.builder().title("Sách " + UUID.randomUUID()).build());
            saveCopy(book, BookCopyStatus.AVAILABLE);
            saveCopy(book, BookCopyStatus.AVAILABLE);
            saveCopy(book, BookCopyStatus.ON_HOLD);
            saveCopy(book, BookCopyStatus.DAMAGED);

            java.util.Map<String, Long> counts = new java.util.HashMap<>();
            for (Object[] row : bookCopyRepository.countGroupedByStatus()) {
                counts.put(row[0].toString(), ((Number) row[1]).longValue());
            }

            assertThat(counts).containsEntry("AVAILABLE", 2L).containsEntry("ON_HOLD", 1L).containsEntry("DAMAGED", 1L);
        }

        private BookCopyEntity saveCopy(BookEntity book, BookCopyStatus status) {
            return bookCopyRepository.save(BookCopyEntity.builder()
                    .book(book).barcode("B-" + UUID.randomUUID().toString().substring(0, 8)).status(status).build());
        }

        private void saveDetail(BorrowOrderEntity order, BookCopyEntity copy, BorrowOrderDetailStatus status) {
            borrowOrderDetailRepository.save(BorrowOrderDetailEntity.builder()
                    .borrowOrder(order).bookCopy(copy).rentalFee(new BigDecimal("10000"))
                    .depositPrice(new BigDecimal("50000")).status(status).build());
        }
    }
}
