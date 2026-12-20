package library.unitest;

import library.dto.admin.AdminCreateBorrowOrderRequest;
import library.dto.admin.returnbook.AdminReturnBookRequestDto;
import library.dto.admin.returnbook.BookReturnDetailRequestDto;
import library.entity.*;
import library.mapper.BookReturnMapper;
import library.repository.*;
import library.service.CacheInvalidationService;
import library.service.FeeCalculatorService;
import library.service.SystemLogService;
import library.service.impl.AdminBorrowServiceImpl;
import library.service.impl.AdminPaymentServiceImpl;
import library.service.impl.BookReturnServiceImpl;
import library.service.impl.BorrowOrderCommandServiceImpl;
import library.service.impl.BorrowOrderQueryServiceImpl;
import library.service.impl.helper.AdminBorrowHelper;
import library.service.impl.helper.BookReturnPaymentHelper;
import library.service.impl.helper.BookReturnValidationHelper;
import library.service.impl.helper.BorrowOrderValidationHelper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static library.unitest.QrBorrowReturnFlowTest.assertBusinessError;
import static library.unitest.QrBorrowReturnFlowTest.copy;
import static library.unitest.QrBorrowReturnFlowTest.detail;
import static library.unitest.QrBorrowReturnFlowTest.order;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Các ca kiểm thử bổ sung TC-30 … TC-39 theo nhận xét của giảng viên (Bảng 4.2 mở rộng).
 * TC-28, TC-40 chạy trên H2 ở {@link BorrowConcurrencyTest}; TC-33, TC-34 ở {@link VnPayCallbackServiceTest};
 * TC-29 ở {@link QrBorrowReturnFlowTest}; TC-37, TC-38 là kiểm thử thủ công trên giao diện.
 */
class BorrowRulesExtendedTest {

    private static Throwable catchEx(Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            return t;
        }
        throw new AssertionError("Expected an exception but none was thrown");
    }

    private static BorrowingPolicyEntity policy() {
        return BorrowingPolicyEntity.builder().maxBooks(5).maxBorrowDays(14).maxExtensions(2).build();
    }

    // ------------------------------------------------------------------ TC-30: thời hạn mượn tối đa

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Thời hạn mượn tối đa (QT-07)")
    class MaxBorrowDuration {
        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock BorrowOrderDetailRepository borrowOrderDetailRepository;
        @Mock FeeCalculatorService feeCalculatorService;
        @Mock AdminBorrowHelper adminBorrowHelper;
        @InjectMocks AdminBorrowServiceImpl adminBorrowService;

        @Mock ReservationRepository reservationRepository;
        @Mock BorrowExtensionRepository borrowExtensionRepository;

        @Test
        @DisplayName("TC-30: Mượn tại quầy vượt thời hạn mượn tối đa (15 ngày > 14 ngày) bị từ chối")
        void counterBorrowOverMaxDaysRejected() {
            when(feeCalculatorService.getActivePolicy()).thenReturn(policy());
            when(adminBorrowHelper.getOrCreateCustomer(any(), any(), any())).thenReturn(CustomerEntity.builder().phone("0900").build());
            AdminCreateBorrowOrderRequest req = AdminCreateBorrowOrderRequest.builder()
                    .phone("0900").bookBarcodes(List.of("B1-AAAAAA")).dueDate(LocalDate.now().plusDays(15)).build();

            assertBusinessError(catchEx(() -> adminBorrowService.createBorrowOrder(req)), HttpStatus.BAD_REQUEST, "14 ngày");
            verify(borrowOrderRepository, never()).save(any());
            verify(adminBorrowHelper, never()).validateAndGetBookCopies(any(), any());
        }

        @Test
        @DisplayName("TC-30: Mượn online vượt thời hạn mượn tối đa bị từ chối, đúng 14 ngày được chấp nhận")
        void onlineBorrowOverMaxDaysRejected() {
            when(feeCalculatorService.getActivePolicy()).thenReturn(policy());
            BorrowOrderValidationHelper helper = new BorrowOrderValidationHelper(reservationRepository, borrowExtensionRepository, feeCalculatorService);
            LocalDate today = LocalDate.now();

            assertBusinessError(catchEx(() -> helper.validateBorrowDatesAndGetDays(today, today.plusDays(15))),
                    HttpStatus.BAD_REQUEST, "14 ngày");
            assertThat(helper.validateBorrowDatesAndGetDays(today, today.plusDays(14))).isEqualTo(14);
        }
    }

    // ------------------------------------------------------------------ TC-31, TC-32: gia hạn

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Gia hạn (QT-15 … QT-17)")
    class Renewal {
        @Mock ReservationRepository reservationRepository;
        @Mock BorrowExtensionRepository borrowExtensionRepository;
        @Mock FeeCalculatorService feeCalculatorService;
        @InjectMocks BorrowOrderValidationHelper helper;

        private BorrowOrderEntity borrowingOrder() {
            BorrowOrderEntity o = order(9, BorrowOrderStatus.BORROWED, LocalDate.now().plusDays(2));
            detail(o, copy(1, "B1-AAAAAA", BookCopyStatus.BORROWED), BorrowOrderDetailStatus.BORROWING);
            return o;
        }

        @Test
        @DisplayName("TC-31: Gia hạn khi có độc giả khác đang đặt giữ đầu sách bị từ chối")
        void renewalBlockedByReservation() {
            when(feeCalculatorService.getActivePolicy()).thenReturn(policy());
            when(reservationRepository.existsByBookIdAndStatus(1, ReservationStatus.PENDING)).thenReturn(true);

            assertBusinessError(catchEx(() -> helper.validateRenewalConditions(borrowingOrder())),
                    HttpStatus.BAD_REQUEST, "đang có người đặt giữ");
        }

        @Test
        @DisplayName("TC-32: Gia hạn vượt số lần cho phép (đã gia hạn 2/2 lần) bị từ chối")
        void renewalOverLimitRejected() {
            when(feeCalculatorService.getActivePolicy()).thenReturn(policy());
            when(reservationRepository.existsByBookIdAndStatus(anyInt(), any())).thenReturn(false);
            when(borrowExtensionRepository.countByBorrowOrderIdAndStatus(9, BorrowExtensionStatus.APPROVED)).thenReturn(2L);

            assertBusinessError(catchEx(() -> helper.validateRenewalConditions(borrowingOrder())),
                    HttpStatus.BAD_REQUEST, "vượt quá số lần gia hạn");
        }

        @Test
        @DisplayName("TC-32: Gia hạn lần thứ 2 (đã gia hạn 1/2 lần) được chấp nhận")
        void renewalWithinLimitAccepted() {
            when(feeCalculatorService.getActivePolicy()).thenReturn(policy());
            when(reservationRepository.existsByBookIdAndStatus(anyInt(), any())).thenReturn(false);
            when(borrowExtensionRepository.countByBorrowOrderIdAndStatus(9, BorrowExtensionStatus.APPROVED)).thenReturn(1L);

            helper.validateRenewalConditions(borrowingOrder());
        }
    }

    // ------------------------------------------------------------------ TC-35: hủy phiếu đã đóng cọc và hoàn tiền

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Hủy phiếu và hoàn tiền (QT-23, QT-28, QT-31)")
    class CancelAndRefund {
        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock BorrowOrderDetailRepository borrowOrderDetailRepository;
        @Mock BookCopyRepository bookCopyRepository;
        @Mock PaymentRepository paymentRepository;
        @Mock CacheInvalidationService cacheInvalidationService;
        @InjectMocks BorrowOrderCommandServiceImpl commandService;

        @Mock UserRepository userRepository;
        @InjectMocks AdminPaymentServiceImpl paymentService;

        @Test
        @DisplayName("TC-35: Độc giả hủy phiếu đã đóng cọc: phiếu Đã hủy, bản sao về Sẵn sàng, khoản cọc giữ nguyên để hoàn")
        void cancelPaidOrderKeepsDepositForRefund() {
            UserEntity user = UserEntity.builder().email("reader@lib.vn").build();
            user.setId(7);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.PENDING, LocalDate.now().plusDays(7));
            o.getCustomer().setUser(user);
            BookCopyEntity c = copy(1, "B1-AAAAAA", BookCopyStatus.ON_HOLD);
            BorrowOrderDetailEntity d = detail(o, c, BorrowOrderDetailStatus.BORROWING);
            when(borrowOrderRepository.findByOrderCode("BO-TEST9")).thenReturn(Optional.of(o));
            when(borrowOrderDetailRepository.findByBorrowOrder(o)).thenReturn(List.of(d));

            commandService.cancelBorrowOrder("BO-TEST9", 7);

            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.CANCELLED);
            assertThat(d.getStatus()).isEqualTo(BorrowOrderDetailStatus.CANCELLED);
            assertThat(c.getStatus()).isEqualTo(BookCopyStatus.AVAILABLE);
            // Giao dịch cọc không bị sửa hay xóa: vẫn ở trạng thái Đã thanh toán để thủ thư hoàn tiền
            verifyNoInteractions(paymentRepository);
        }

        @Test
        @DisplayName("TC-35: Hoàn tiền cọc chỉ thực hiện được một lần; lần thứ hai bị từ chối")
        void refundOnlyOnce() {
            PaymentEntity deposit = PaymentEntity.builder()
                    .paymentType(PaymentType.DEPOSIT).paymentStatus(PaymentStatus.SUCCESS).amount(new BigDecimal("50000")).build();
            deposit.setId(5);
            UserEntity librarian = UserEntity.builder().email("librarian@lib.vn").fullName("Thủ thư").build();
            librarian.setId(2);
            when(paymentRepository.findById(5)).thenReturn(Optional.of(deposit));
            when(paymentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(userRepository.findByEmail("librarian@lib.vn")).thenReturn(Optional.of(librarian));

            paymentService.refundPayment(5, "librarian@lib.vn");
            assertThat(deposit.getPaymentStatus()).isEqualTo(PaymentStatus.REFUNDED);
            assertThat(deposit.getProcessedBy()).isEqualTo(2);

            assertBusinessError(catchEx(() -> paymentService.refundPayment(5, "librarian@lib.vn")),
                    HttpStatus.BAD_REQUEST, "đã thanh toán");
            verify(paymentRepository, times(1)).save(any());
        }

        @Test
        @DisplayName("TC-35: Không thể hủy phiếu đã nhận sách (Đang mượn)")
        void cannotCancelBorrowedOrder() {
            UserEntity user = UserEntity.builder().build();
            user.setId(7);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.BORROWED, LocalDate.now().plusDays(7));
            o.getCustomer().setUser(user);
            when(borrowOrderRepository.findByOrderCode("BO-TEST9")).thenReturn(Optional.of(o));

            assertBusinessError(catchEx(() -> commandService.cancelBorrowOrder("BO-TEST9", 7)),
                    HttpStatus.BAD_REQUEST, "chờ duyệt hoặc chờ lấy sách");
            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.BORROWED);
        }
    }

    // ------------------------------------------------------------------ TC-36: trả từng phần

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Trả từng phần (QT-20, QT-22)")
    class PartialReturn {
        private static final BigDecimal LATE_FEE_PER_BOOK = new BigDecimal("20000");

        @Mock BookReturnRepository bookReturnRepository;
        @Mock BookCopyRepository bookCopyRepository;
        @Mock FeeCalculatorService feeCalculatorService;
        @Mock CacheInvalidationService cacheInvalidationService;
        @Mock BookReturnMapper bookReturnMapper;
        @Mock BookReturnValidationHelper validationHelper;
        @Mock FineRepository fineRepository;
        @Mock BorrowOrderDetailRepository borrowOrderDetailRepository;
        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock ReservationRepository reservationRepository;
        @Mock library.service.EmailService emailService;

        private AdminReturnBookRequestDto request(int... copyIds) {
            List<BookReturnDetailRequestDto> details = new ArrayList<>();
            for (int id : copyIds) {
                BookReturnDetailRequestDto d = new BookReturnDetailRequestDto();
                d.setBookCopyId(id);
                d.setConditionStatus(ConditionStatus.NORMAL);
                details.add(d);
            }
            AdminReturnBookRequestDto req = new AdminReturnBookRequestDto();
            req.setBorrowOrderId(9);
            req.setDetails(details);
            return req;
        }

        @Test
        @DisplayName("TC-36: Phiếu 3 cuốn quá hạn trả làm 2 lần: phí tính riêng cho từng lần, cuốn đã trả không bị tính lại")
        void partialReturnsChargeEachBookOnce() {
            BookReturnPaymentHelper paymentHelper = new BookReturnPaymentHelper(fineRepository, borrowOrderDetailRepository,
                    bookCopyRepository, borrowOrderRepository, reservationRepository, emailService);
            BookReturnServiceImpl service = new BookReturnServiceImpl(borrowOrderRepository, borrowOrderDetailRepository,
                    bookReturnRepository, fineRepository, null, null, bookCopyRepository, null, null,
                    feeCalculatorService, cacheInvalidationService, bookReturnMapper, validationHelper, paymentHelper);

            BorrowOrderEntity o = order(9, BorrowOrderStatus.OVERDUE, LocalDate.now().minusDays(2));
            BookCopyEntity c1 = copy(1, "B1-AAAAAA", BookCopyStatus.BORROWED);
            BookCopyEntity c2 = copy(2, "B1-BBBBBB", BookCopyStatus.BORROWED);
            BookCopyEntity c3 = copy(3, "B1-CCCCCC", BookCopyStatus.BORROWED);
            detail(o, c1, BorrowOrderDetailStatus.BORROWING);
            detail(o, c2, BorrowOrderDetailStatus.BORROWING);
            detail(o, c3, BorrowOrderDetailStatus.BORROWING);
            when(validationHelper.validateAndGetBorrowOrder(9)).thenReturn(o);
            when(bookCopyRepository.findById(1)).thenReturn(Optional.of(c1));
            when(bookCopyRepository.findById(2)).thenReturn(Optional.of(c2));
            when(bookCopyRepository.findById(3)).thenReturn(Optional.of(c3));
            when(feeCalculatorService.calculateDamageFee(any(), any())).thenReturn(BigDecimal.ZERO);
            when(feeCalculatorService.calculateOverdueFee(any(), any())).thenReturn(LATE_FEE_PER_BOOK);
            when(reservationRepository.findFirstByBookIdAndStatusOrderByReservationDateAsc(any(), any())).thenReturn(Optional.empty());

            // Lần 1: trả 1 cuốn. Phí thuê 10.000 + phạt 20.000 - cọc 50.000 < 0 nên hoàn tất ngay
            service.returnBooks(request(1), "librarian@lib.vn");
            // Lần 2: trả 2 cuốn còn lại
            service.returnBooks(request(2, 3), "librarian@lib.vn");

            ArgumentCaptor<BookReturnEntity> captor = ArgumentCaptor.forClass(BookReturnEntity.class);
            verify(bookReturnRepository, times(2)).save(captor.capture());
            BookReturnEntity first = captor.getAllValues().get(0);
            BookReturnEntity second = captor.getAllValues().get(1);
            assertThat(first.getDetails()).hasSize(1);
            assertThat(first.getTotalFineAmount()).isEqualByComparingTo("20000");
            assertThat(second.getDetails()).hasSize(2);
            assertThat(second.getTotalFineAmount()).isEqualByComparingTo("40000");
            // Tổng phạt bằng đúng 3 cuốn x 20.000, không cuốn nào bị tính hai lần
            assertThat(first.getTotalFineAmount().add(second.getTotalFineAmount())).isEqualByComparingTo("60000");

            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.RETURNED);
            assertThat(List.of(c1.getStatus(), c2.getStatus(), c3.getStatus())).containsOnly(BookCopyStatus.AVAILABLE);

            // Trả lại cuốn đã trả ở lần 1 bị từ chối
            assertBusinessError(catchEx(() -> service.returnBooks(request(1), "librarian@lib.vn")),
                    HttpStatus.BAD_REQUEST, "đã được trả");
        }
    }

    // ------------------------------------------------------------------ TC-41: phí gia hạn và phạt trước gia hạn

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Thu phí gia hạn khi trả sách (QT-17, QT-18)")
    class RenewalFees {
        private static final BigDecimal LATE_PER_BOOK = new BigDecimal("30000");
        private static final BigDecimal EXTENSION_PER_BOOK = new BigDecimal("35000");

        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock BorrowExtensionRepository borrowExtensionRepository;
        @Mock BorrowOrderDetailRepository borrowOrderDetailRepository;
        @Mock FeeCalculatorService feeCalculatorService;
        @Mock SystemLogService systemLogService;
        @Mock CacheInvalidationService cacheInvalidationService;
        @InjectMocks AdminBorrowServiceImpl adminBorrowService;

        @Mock BookReturnRepository bookReturnRepository;
        @Mock BookCopyRepository bookCopyRepository;
        @Mock BookReturnMapper bookReturnMapper;
        @Mock BookReturnValidationHelper validationHelper;
        @Mock FineRepository fineRepository;
        @Mock ReservationRepository reservationRepository;
        @Mock library.service.EmailService emailService;

        @Test
        @DisplayName("TC-41: Gia hạn khi đã trễ 3 ngày: mỗi cuốn đang mượn được ghi phí gia hạn và phạt những ngày đã trễ")
        void renewalWhileOverdueRecordsFeesPerBook() {
            LocalDate today = LocalDate.now();
            // Độc giả đã gửi yêu cầu khi phiếu trễ 3 ngày: phiếu ở trạng thái Chờ gia hạn, chờ thủ thư duyệt
            BorrowOrderEntity o = order(9, BorrowOrderStatus.PENDING_RENEWAL, today.minusDays(3));
            o.setSubtotalFee(new BigDecimal("30000"));
            o.setTotalFee(new BigDecimal("30000"));
            BorrowOrderDetailEntity d1 = detail(o, copy(1, "B1-AAAAAA", BookCopyStatus.BORROWED), BorrowOrderDetailStatus.BORROWING);
            BorrowOrderDetailEntity d2 = detail(o, copy(2, "B1-BBBBBB", BookCopyStatus.BORROWED), BorrowOrderDetailStatus.BORROWING);
            BorrowOrderDetailEntity returned = detail(o, copy(3, "B1-CCCCCC", BookCopyStatus.AVAILABLE), BorrowOrderDetailStatus.RETURNED);
            BorrowExtensionEntity extension = BorrowExtensionEntity.builder()
                    .borrowOrder(o).requestedAt(java.time.LocalDateTime.now()).requestedDueDate(today.plusDays(7))
                    .status(BorrowExtensionStatus.PENDING).build();

            when(borrowOrderRepository.findByOrderCode("BO-TEST9")).thenReturn(Optional.of(o));
            when(borrowExtensionRepository.findFirstByBorrowOrderIdAndStatusOrderByRequestedAtDesc(9, BorrowExtensionStatus.PENDING))
                    .thenReturn(Optional.of(extension));
            when(borrowOrderDetailRepository.findByBorrowOrderId(9)).thenReturn(o.getOrderDetails());
            when(feeCalculatorService.calculateOverdueFee(today.minusDays(3), today)).thenReturn(LATE_PER_BOOK);
            when(feeCalculatorService.calculateRentalFee(today, today.plusDays(7), 1)).thenReturn(EXTENSION_PER_BOOK);

            adminBorrowService.processRenewal("BO-TEST9", new library.dto.admin.AdminRenewalRequestDto(true));

            assertThat(List.of(d1.getCarriedLateFee(), d2.getCarriedLateFee())).allSatisfy(f -> assertThat(f).isEqualByComparingTo(LATE_PER_BOOK));
            assertThat(List.of(d1.getExtensionFee(), d2.getExtensionFee())).allSatisfy(f -> assertThat(f).isEqualByComparingTo(EXTENSION_PER_BOOK));
            // Cuốn đã trả trước đó không bị tính phí gia hạn
            assertThat(returned.extensionFeeOrZero()).isZero();
            assertThat(returned.carriedLateFeeOrZero()).isZero();
            // Phạt tính cho 2 cuốn (QT-22), không phải 1 lần cho cả phiếu
            assertThat(o.getSubtotalFee()).isEqualByComparingTo("100000");   // 30.000 + 2 x 35.000
            assertThat(o.getTotalFee()).isEqualByComparingTo("160000");      // 30.000 + 2 x 30.000 + 2 x 35.000
            assertThat(o.getDueDate()).isEqualTo(today.plusDays(7));
            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.BORROWED);
        }

        @Test
        @DisplayName("TC-41: Trả cuốn đã gia hạn: thu đủ phí thuê, phí gia hạn và phạt trước gia hạn, không tính trùng")
        void returnAfterRenewalCollectsExtensionFees() {
            BookReturnPaymentHelper paymentHelper = new BookReturnPaymentHelper(fineRepository, borrowOrderDetailRepository,
                    bookCopyRepository, borrowOrderRepository, reservationRepository, emailService);
            BookReturnServiceImpl returnService = new BookReturnServiceImpl(borrowOrderRepository, borrowOrderDetailRepository,
                    bookReturnRepository, fineRepository, null, null, bookCopyRepository, null, null,
                    feeCalculatorService, cacheInvalidationService, bookReturnMapper, validationHelper, paymentHelper);

            BorrowOrderEntity o = order(9, BorrowOrderStatus.BORROWED, LocalDate.now().plusDays(4));
            BookCopyEntity c = copy(1, "B1-AAAAAA", BookCopyStatus.BORROWED);
            BorrowOrderDetailEntity d = detail(o, c, BorrowOrderDetailStatus.BORROWING);   // phí thuê 10.000, cọc 50.000
            d.setExtensionFee(EXTENSION_PER_BOOK);
            d.setCarriedLateFee(LATE_PER_BOOK);
            o.setSubtotalFee(new BigDecimal("45000"));
            o.setTotalFee(new BigDecimal("75000"));
            when(validationHelper.validateAndGetBorrowOrder(9)).thenReturn(o);
            when(bookCopyRepository.findById(1)).thenReturn(Optional.of(c));
            when(feeCalculatorService.calculateDamageFee(any(), any())).thenReturn(BigDecimal.ZERO);

            BookReturnDetailRequestDto item = new BookReturnDetailRequestDto();
            item.setBookCopyId(1);
            item.setConditionStatus(ConditionStatus.NORMAL);
            AdminReturnBookRequestDto req = new AdminReturnBookRequestDto();
            req.setBorrowOrderId(9);
            req.setDetails(new ArrayList<>(List.of(item)));
            returnService.returnBooks(req, "librarian@lib.vn");

            ArgumentCaptor<BookReturnEntity> captor = ArgumentCaptor.forClass(BookReturnEntity.class);
            verify(bookReturnRepository).save(captor.capture());
            // Hạn trả mới chưa qua nên phạt chỉ gồm 30.000 trễ trước khi gia hạn
            assertThat(captor.getValue().getTotalFineAmount()).isEqualByComparingTo("30000");
            // Phải trả = phí thuê 10.000 + phí gia hạn 35.000 + phạt 30.000 - cọc 50.000 = 25.000
            assertThat(paymentHelper.calculateAmountToPayForReturn(captor.getValue())).isEqualByComparingTo("25000");
            // Khoản phạt đã chuyển sang lượt trả nên được bỏ khỏi tổng phí phiếu, hiển thị không bị cộng hai lần
            assertThat(o.getTotalFee()).isEqualByComparingTo("45000");
        }
    }

    // ------------------------------------------------------------------ TC-43 … TC-45: duyệt gia hạn, giao sách

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Gia hạn do thủ thư duyệt (CN-DG04, CN-TT08) và giao sách (QT-13)")
    class RenewalApprovalAndPickup {
        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock BorrowOrderDetailRepository borrowOrderDetailRepository;
        @Mock BorrowExtensionRepository borrowExtensionRepository;
        @Mock ReservationRepository reservationRepository;
        @Mock BookCopyRepository bookCopyRepository;
        @Mock FeeCalculatorService feeCalculatorService;
        @Mock SystemLogService systemLogService;
        @Mock CacheInvalidationService cacheInvalidationService;
        @Mock BorrowOrderValidationHelper validationHelper;
        @Mock library.service.AdminBorrowService adminBorrowServiceMock;
        @Mock library.service.NotificationService notificationService;
        @InjectMocks BorrowOrderCommandServiceImpl commandService;

        @Test
        @DisplayName("TC-43: Độc giả gửi yêu cầu gia hạn: phiếu chuyển sang Chờ gia hạn, chưa đổi hạn trả, chờ thủ thư duyệt")
        void readerRenewalWaitsForLibrarian() {
            when(feeCalculatorService.getActivePolicy()).thenReturn(BorrowingPolicyEntity.builder().maxBorrowDays(14).build());
            LocalDate due = LocalDate.now().plusDays(2);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.BORROWED, due);
            when(borrowOrderRepository.findByOrderCodeAndCustomerUserId("BO-TEST9", 7)).thenReturn(Optional.of(o));

            commandService.renewBorrowOrder("BO-TEST9", 7, new library.dto.borrow.BorrowExtensionRequestDto(7), null);

            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.PENDING_RENEWAL);
            assertThat(o.getDueDate()).isEqualTo(due);
            ArgumentCaptor<BorrowExtensionEntity> captor = ArgumentCaptor.forClass(BorrowExtensionEntity.class);
            verify(borrowExtensionRepository).save(captor.capture());
            assertThat(captor.getValue().getStatus()).isEqualTo(BorrowExtensionStatus.PENDING);
            assertThat(captor.getValue().getRequestedDueDate()).isEqualTo(due.plusDays(7));
            verify(adminBorrowServiceMock, never()).processRenewal(any(), any());
        }

        @Test
        @DisplayName("TC-44: Thủ thư duyệt gia hạn khi đã phát sinh người đặt giữ: bị từ chối; phiếu không có yêu cầu chờ duyệt: bị từ chối")
        void approvalRecheckedAtApproveTime() {
            library.service.impl.AdminBorrowServiceImpl adminService = new library.service.impl.AdminBorrowServiceImpl(
                    borrowOrderRepository, borrowOrderDetailRepository, borrowExtensionRepository, feeCalculatorService,
                    systemLogService, cacheInvalidationService, null, null, bookCopyRepository, null, notificationService, reservationRepository, null);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.PENDING_RENEWAL, LocalDate.now().plusDays(2));
            BorrowOrderDetailEntity d = detail(o, copy(1, "B1-AAAAAA", BookCopyStatus.BORROWED), BorrowOrderDetailStatus.BORROWING);
            when(borrowOrderRepository.findByOrderCode("BO-TEST9")).thenReturn(Optional.of(o));
            when(borrowOrderDetailRepository.findByBorrowOrderId(9)).thenReturn(List.of(d));
            when(borrowExtensionRepository.findFirstByBorrowOrderIdAndStatusOrderByRequestedAtDesc(9, BorrowExtensionStatus.PENDING))
                    .thenReturn(Optional.of(BorrowExtensionEntity.builder().borrowOrder(o).status(BorrowExtensionStatus.PENDING)
                            .requestedAt(java.time.LocalDateTime.now()).requestedDueDate(LocalDate.now().plusDays(9)).build()));
            when(reservationRepository.existsByBookIdAndStatus(1, ReservationStatus.PENDING)).thenReturn(true);

            assertBusinessError(catchEx(() -> adminService.processRenewal("BO-TEST9", new library.dto.admin.AdminRenewalRequestDto(true))),
                    HttpStatus.BAD_REQUEST, "đang có người đặt giữ");
            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.PENDING_RENEWAL);

            o.setStatus(BorrowOrderStatus.BORROWED);
            assertBusinessError(catchEx(() -> adminService.processRenewal("BO-TEST9", new library.dto.admin.AdminRenewalRequestDto(true))),
                    HttpStatus.BAD_REQUEST, "không có yêu cầu gia hạn");
        }

        @Test
        @DisplayName("TC-45: Giao sách cho phiếu Chờ nhận sách: phiếu và bản sao chuyển sang Đang mượn (QT-13)")
        void pickupMovesCopyToBorrowed() {
            library.service.impl.AdminBorrowServiceImpl adminService = new library.service.impl.AdminBorrowServiceImpl(
                    borrowOrderRepository, borrowOrderDetailRepository, borrowExtensionRepository, feeCalculatorService,
                    systemLogService, cacheInvalidationService, null, null, bookCopyRepository, null, notificationService, reservationRepository, null);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.READY, LocalDate.now().plusDays(7));
            UserEntity owner = UserEntity.builder().build();
            o.getCustomer().setUser(owner);
            BookCopyEntity c = copy(1, "B1-AAAAAA", BookCopyStatus.ON_HOLD);
            BorrowOrderDetailEntity d = detail(o, c, BorrowOrderDetailStatus.BORROWING);
            when(borrowOrderRepository.findByOrderCode("BO-TEST9")).thenReturn(Optional.of(o));
            when(borrowOrderDetailRepository.findByBorrowOrderId(9)).thenReturn(List.of(d));

            // Giao diện gọi API đổi trạng thái chung; hệ thống phải đi qua đúng nghiệp vụ giao sách
            adminService.updateBorrowStatus("BO-TEST9", BorrowOrderStatus.BORROWED);

            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.BORROWED);
            assertThat(c.getStatus()).isEqualTo(BookCopyStatus.BORROWED);
            assertThat(o.getBorrowDate()).isEqualTo(LocalDate.now());
        }
    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Trả sách khi yêu cầu gia hạn còn chờ duyệt")
    class ReturnDuringPendingRenewal {
        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock UserRepository userRepository;
        @Mock AssistantRepository assistantRepository;
        @Mock BorrowExtensionRepository borrowExtensionRepository;
        @InjectMocks BookReturnValidationHelper helper;

        @Test
        @DisplayName("TC-46: Độc giả trả sách khi yêu cầu gia hạn còn chờ duyệt: yêu cầu bị hủy, phiếu trả được bình thường")
        void pendingRenewalCancelledOnReturn() {
            BorrowOrderEntity o = order(9, BorrowOrderStatus.PENDING_RENEWAL, LocalDate.now().plusDays(1));
            BorrowExtensionEntity ext = BorrowExtensionEntity.builder().borrowOrder(o).status(BorrowExtensionStatus.PENDING).build();
            when(borrowOrderRepository.findById(9)).thenReturn(Optional.of(o));
            when(borrowExtensionRepository.findFirstByBorrowOrderIdAndStatusOrderByRequestedAtDesc(9, BorrowExtensionStatus.PENDING))
                    .thenReturn(Optional.of(ext));

            assertThat(helper.validateAndGetBorrowOrder(9)).isSameAs(o);
            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.BORROWED);
            assertThat(ext.getStatus()).isEqualTo(BorrowExtensionStatus.REJECTED);
        }
    }

    // ------------------------------------------------------------------ TC-47, TC-48: đặt giữ, chính sách mượn

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Hủy giữ chỗ và kiểm tra chính sách mượn")
    class ReservationAndPolicy {
        @Mock ReservationRepository reservationRepository;
        @Mock BookCopyRepository bookCopyRepository;
        @Mock library.service.EmailService emailService;
        @Mock library.service.impl.helper.ReservationQueueHelper queueHelper;
        @Mock SystemLogService systemLogService;
        @InjectMocks library.service.impl.ReservationServiceImpl reservationService;

        @Test
        @DisplayName("TC-47: Người được giữ chỗ tự hủy: bản sao chuyển ngay cho người kế tiếp, hoặc về Sẵn sàng nếu không còn ai chờ (QT-27)")
        void cancelNotifiedReservationReleasesCopy() {
            CustomerEntity holder = CustomerEntity.builder().fullName("Người giữ chỗ").phone("0901").build();
            holder.setId(5);
            BookEntity book = QrBorrowReturnFlowTest.book(1, "Lập trình Java");
            ReservationEntity res = ReservationEntity.builder().customer(holder).book(book).status(ReservationStatus.NOTIFIED).build();
            res.setId(3);
            when(reservationRepository.findById(3)).thenReturn(Optional.of(res));

            reservationService.cancelReservation(3, 5);

            assertThat(res.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
            verify(queueHelper).releaseReservedCopy(book);

            // Hàng đợi chung: không còn ai chờ thì bản sao về Sẵn sàng; còn người chờ thì người đó được thông báo
            library.service.impl.helper.ReservationQueueHelper realHelper =
                    new library.service.impl.helper.ReservationQueueHelper(reservationRepository, bookCopyRepository, emailService);
            BookCopyEntity reserved = copy(1, "B1-AAAAAA", BookCopyStatus.RESERVED);
            when(bookCopyRepository.findFirstByBookIdAndStatus(1, BookCopyStatus.RESERVED)).thenReturn(reserved);
            when(reservationRepository.findFirstByBookIdAndStatusOrderByReservationDateAsc(1, ReservationStatus.PENDING))
                    .thenReturn(Optional.empty());
            realHelper.releaseReservedCopy(book);
            assertThat(reserved.getStatus()).isEqualTo(BookCopyStatus.AVAILABLE);

            CustomerEntity next = CustomerEntity.builder().fullName("Người kế tiếp").email("next@lib.vn").build();
            ReservationEntity nextRes = ReservationEntity.builder().customer(next).book(book).status(ReservationStatus.PENDING).build();
            reserved.setStatus(BookCopyStatus.RESERVED);
            when(reservationRepository.findFirstByBookIdAndStatusOrderByReservationDateAsc(1, ReservationStatus.PENDING))
                    .thenReturn(Optional.of(nextRes));
            realHelper.releaseReservedCopy(book);
            assertThat(reserved.getStatus()).isEqualTo(BookCopyStatus.RESERVED);
            assertThat(nextRes.getStatus()).isEqualTo(ReservationStatus.NOTIFIED);
            verify(emailService).sendReservationAvailableEmail(eq("next@lib.vn"), any(), any(), any());
        }

        @Test
        @DisplayName("TC-48: Lưu chính sách mượn với giá trị không hợp lệ (số ngày 0, phí âm) bị từ chối")
        void invalidPolicyRejected() {
            BorrowingPolicyEntity zeroDays = BorrowingPolicyEntity.builder().maxBorrowDays(0).maxBooks(5).build();
            assertBusinessError(catchEx(() -> library.service.impl.helper.BorrowingPolicyValidator.validate(zeroDays)),
                    HttpStatus.BAD_REQUEST, "Thời hạn mượn tối đa");
            BorrowingPolicyEntity negativeFine = BorrowingPolicyEntity.builder().maxBorrowDays(14).maxBooks(5)
                    .overdueFinePerDay(new BigDecimal("-1000")).build();
            assertBusinessError(catchEx(() -> library.service.impl.helper.BorrowingPolicyValidator.validate(negativeFine)),
                    HttpStatus.BAD_REQUEST, "Phí phạt quá hạn");
            library.service.impl.helper.BorrowingPolicyValidator.validate(policy());
        }
    }

    // ------------------------------------------------------------------ TC-39: quyền truy cập phiếu

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Quyền truy cập phiếu mượn")
    class Ownership {
        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock library.mapper.BorrowOrderMapper borrowOrderMapper;
        @InjectMocks BorrowOrderQueryServiceImpl queryService;

        @Mock BorrowOrderDetailRepository borrowOrderDetailRepository;
        @Mock BookCopyRepository bookCopyRepository;
        @InjectMocks BorrowOrderCommandServiceImpl commandService;

        @Test
        @DisplayName("TC-39: Độc giả xem chi tiết phiếu mượn của người khác bị từ chối")
        void cannotViewOthersOrder() {
            // Phiếu BO-TEST9 thuộc người dùng 7; người dùng 8 truy vấn theo mã phiếu + id của mình nên không tìm thấy
            when(borrowOrderRepository.findByOrderCodeAndCustomerUserId("BO-TEST9", 8)).thenReturn(Optional.empty());

            assertBusinessError(catchEx(() -> queryService.getBorrowOrderDetail("BO-TEST9", 8)), HttpStatus.NOT_FOUND, "");
            verifyNoInteractions(borrowOrderMapper);
        }

        @Test
        @DisplayName("TC-39: Độc giả hủy phiếu mượn của người khác bị từ chối (403)")
        void cannotCancelOthersOrder() {
            UserEntity owner = UserEntity.builder().build();
            owner.setId(7);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.PENDING, LocalDate.now().plusDays(7));
            o.getCustomer().setUser(owner);
            when(borrowOrderRepository.findByOrderCode("BO-TEST9")).thenReturn(Optional.of(o));

            assertBusinessError(catchEx(() -> commandService.cancelBorrowOrder("BO-TEST9", 8)), HttpStatus.FORBIDDEN, "không có quyền");
            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.PENDING);
        }
    }
}
