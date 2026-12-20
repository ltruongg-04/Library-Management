package library.unitest;

import library.common.exception.CustomBusinessException;
import library.dto.admin.AdminCreateBorrowOrderRequest;
import library.entity.BookCopyEntity;
import library.entity.BookCopyStatus;
import library.entity.BookEntity;
import library.entity.BorrowingPolicyEntity;
import library.mapper.AdminBorrowOrderMapper;
import library.repository.BookCopyRepository;
import library.repository.BookRepository;
import library.repository.BorrowOrderDetailRepository;
import library.repository.BorrowOrderRepository;
import library.repository.CustomerRepository;
import library.service.AdminBorrowService;
import library.service.CacheInvalidationService;
import library.service.EmailService;
import library.service.FeeCalculatorService;
import library.service.NotificationService;
import library.service.SystemLogService;
import library.service.impl.AdminBorrowServiceImpl;
import library.service.impl.helper.AdminBorrowHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * TC-28 và TC-40 cần giao dịch, khóa dòng và rollback thật nên chạy trên H2 thay vì mock repository.
 */
@DataJpaTest(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Import({AdminBorrowServiceImpl.class, AdminBorrowHelper.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BorrowConcurrencyTest {

    @Autowired private AdminBorrowService adminBorrowService;
    @Autowired private BookRepository bookRepository;
    @Autowired private BookCopyRepository bookCopyRepository;
    @Autowired private BorrowOrderRepository borrowOrderRepository;
    @Autowired private BorrowOrderDetailRepository borrowOrderDetailRepository;
    @Autowired private CustomerRepository customerRepository;

    @MockitoBean private FeeCalculatorService feeCalculatorService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private CacheInvalidationService cacheInvalidationService;
    @MockitoBean private AdminBorrowOrderMapper adminBorrowOrderMapper;
    @MockitoBean private EmailService emailService;
    @MockitoBean private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        when(feeCalculatorService.getActivePolicy())
                .thenReturn(BorrowingPolicyEntity.builder().maxBooks(5).maxBorrowDays(14).build());
        when(feeCalculatorService.calculateRentalFee(any(), any(), anyInt())).thenReturn(new BigDecimal("5000"));
    }

    @AfterEach
    void tearDown() {
        borrowOrderDetailRepository.deleteAll();
        borrowOrderRepository.deleteAll();
        bookCopyRepository.deleteAll();
        bookRepository.deleteAll();
        customerRepository.deleteAll();
    }

    @Test
    @DisplayName("TC-28: Hai thủ thư đồng thời cho mượn cùng một bản sao: chỉ một giao dịch thành công")
    void twoLibrariansBorrowSameCopyConcurrently() throws Exception {
        BookCopyEntity copy = createCopy();
        // Giữ giao dịch đầu tiên sau khi đã khóa bản sao, để giao dịch thứ hai chắc chắn chạy chồng lên
        when(feeCalculatorService.calculateRentalFee(any(), any(), anyInt())).thenAnswer(call -> {
            Thread.sleep(300);
            return new BigDecimal("5000");
        });

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Future<?>> results = new ArrayList<>();
        try {
            for (String phone : List.of("0911111111", "0922222222")) {
                Callable<Object> borrow = () -> {
                    start.await();
                    return adminBorrowService.createBorrowOrder(request(phone, copy.getBarcode()));
                };
                results.add(executor.submit(borrow));
            }
            start.countDown();

            int succeeded = 0;
            List<Throwable> failures = new ArrayList<>();
            for (Future<?> result : results) {
                try {
                    result.get(15, TimeUnit.SECONDS);
                    succeeded++;
                } catch (ExecutionException e) {
                    failures.add(e.getCause());
                }
            }

            assertThat(succeeded).isEqualTo(1);
            assertThat(failures).hasSize(1);
            // Giao dịch thứ hai chờ khóa, đọc lại thấy bản sao đã Đang mượn nên bị từ chối theo QT-04
            assertThat(failures.get(0)).isInstanceOf(CustomBusinessException.class)
                    .hasMessageContaining("không sẵn sàng để mượn");
        } finally {
            executor.shutdownNow();
        }

        assertThat(borrowOrderRepository.count()).isEqualTo(1);
        assertThat(borrowOrderDetailRepository.count()).isEqualTo(1);
        assertThat(bookCopyRepository.findById(copy.getId()).orElseThrow().getStatus()).isEqualTo(BookCopyStatus.BORROWED);
    }

    @Test
    @DisplayName("TC-40: Lỗi giữa chừng khi xác nhận mượn: toàn bộ giao dịch bị hủy, không phát sinh dữ liệu dở dang")
    void failureDuringBorrowRollsBackEverything() {
        BookCopyEntity copy1 = createCopy();
        BookCopyEntity copy2 = createCopy();
        // Bước cuối (ghi nhật ký) thất bại sau khi phiếu, chi tiết phiếu và trạng thái bản sao đã được ghi
        doThrow(new IllegalStateException("Mất kết nối")).when(systemLogService).logAction(anyString(), anyString());

        assertThatThrownBy(() -> adminBorrowService.createBorrowOrder(
                AdminCreateBorrowOrderRequest.builder()
                        .phone("0933333333").fullName("Khách thử")
                        .bookBarcodes(List.of(copy1.getBarcode(), copy2.getBarcode()))
                        .dueDate(LocalDate.now().plusDays(7)).build()))
                .isInstanceOf(IllegalStateException.class);

        assertThat(borrowOrderRepository.count()).isZero();
        assertThat(borrowOrderDetailRepository.count()).isZero();
        assertThat(customerRepository.count()).isZero();
        assertThat(bookCopyRepository.findById(copy1.getId()).orElseThrow().getStatus()).isEqualTo(BookCopyStatus.AVAILABLE);
        assertThat(bookCopyRepository.findById(copy2.getId()).orElseThrow().getStatus()).isEqualTo(BookCopyStatus.AVAILABLE);
    }

    private AdminCreateBorrowOrderRequest request(String phone, String barcode) {
        return AdminCreateBorrowOrderRequest.builder()
                .phone(phone).fullName("Độc giả " + phone)
                .bookBarcodes(List.of(barcode))
                .dueDate(LocalDate.now().plusDays(7)).build();
    }

    private BookCopyEntity createCopy() {
        BookEntity book = bookRepository.save(BookEntity.builder()
                .title("Sách " + UUID.randomUUID()).depositPrice(new BigDecimal("50000")).build());
        return bookCopyRepository.save(BookCopyEntity.builder()
                .book(book)
                .barcode("B" + book.getId() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .status(BookCopyStatus.AVAILABLE)
                .build());
    }
}
