package library.unitest;

import library.common.exception.CustomBusinessException;
import library.dto.admin.AdminBorrowOrderDto;
import library.dto.admin.AdminCreateBorrowOrderRequest;
import library.dto.admin.CopyBorrowLookupDto;
import library.dto.admin.returnbook.AdminReturnBookRequestDto;
import library.dto.admin.returnbook.BookReturnDetailRequestDto;
import library.dto.response.BookCopyResponse;
import library.entity.*;
import library.mapper.BookReturnMapper;
import library.repository.*;
import library.service.CacheInvalidationService;
import library.service.FeeCalculatorService;
import library.service.SystemLogService;
import library.service.impl.AdminBorrowServiceImpl;
import library.service.impl.BookCopyServiceImpl;
import library.service.impl.BookReturnServiceImpl;
import library.service.impl.helper.AdminBorrowHelper;
import library.service.impl.helper.BookReturnPaymentHelper;
import library.service.impl.helper.BookReturnValidationHelper;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Kiểm thử đơn vị cho luồng mượn/trả sách bằng mã QR của bản sao sách.
 * Mã ca kiểm thử (TC-xx) trùng với bảng ca kiểm thử trong Chương 4 của báo cáo.
 */
class QrBorrowReturnFlowTest {

    private static final BigDecimal DEPOSIT = new BigDecimal("50000");
    private static final BigDecimal RENTAL = new BigDecimal("10000");

    static BookEntity book(int id, String title) {
        BookEntity book = BookEntity.builder().title(title).depositPrice(DEPOSIT).build();
        book.setId(id);
        return book;
    }

    static BookCopyEntity copy(int id, String barcode, BookCopyStatus status) {
        BookCopyEntity copy = BookCopyEntity.builder().barcode(barcode).status(status).book(book(1, "Lập trình Java")).build();
        copy.setId(id);
        return copy;
    }

    static BorrowOrderEntity order(int id, BorrowOrderStatus status, LocalDate dueDate) {
        CustomerEntity customer = CustomerEntity.builder().fullName("Nguyễn Văn A").phone("0900000000").build();
        BorrowOrderEntity order = BorrowOrderEntity.builder()
                .orderCode("BO-TEST" + id).status(status).dueDate(dueDate).customer(customer).build();
        order.setId(id);
        return order;
    }

    static BorrowOrderDetailEntity detail(BorrowOrderEntity order, BookCopyEntity copy, BorrowOrderDetailStatus status) {
        BorrowOrderDetailEntity detail = BorrowOrderDetailEntity.builder()
                .borrowOrder(order).bookCopy(copy).rentalFee(RENTAL).depositPrice(DEPOSIT).status(status).build();
        order.getOrderDetails().add(detail);
        return detail;
    }

    static void assertBusinessError(Throwable ex, HttpStatus status, String messagePart) {
        assertThat(ex).isInstanceOf(CustomBusinessException.class);
        assertThat(((CustomBusinessException) ex).getHttpStatus()).isEqualTo(status);
        assertThat(ex.getMessage()).contains(messagePart);
    }

    // ------------------------------------------------------------------ Đọc QR

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Nhận diện bản sao từ nội dung QR")
    class CopyLookup {
        @Mock BookCopyRepository bookCopyRepository;
        @Mock BookRepository bookRepository;
        @Mock CacheInvalidationService cacheInvalidationService;
        @InjectMocks BookCopyServiceImpl bookCopyService;

        @Test
        @DisplayName("TC-08: QR hợp lệ (có khoảng trắng, chữ thường) được chuẩn hóa và trả về đúng bản sao")
        void validQrIsNormalized() {
            when(bookCopyRepository.findByBarcode("B1-3F9A1C"))
                    .thenReturn(Optional.of(copy(7, "B1-3F9A1C", BookCopyStatus.AVAILABLE)));

            BookCopyResponse res = bookCopyService.getCopyByBarcode("  b1-3f9a1c \n");

            assertThat(res.getId()).isEqualTo(7);
            assertThat(res.getBookTitle()).isEqualTo("Lập trình Java");
            assertThat(res.getStatus()).isEqualTo(BookCopyStatus.AVAILABLE);
        }

        @Test
        @DisplayName("TC-09: QR không tồn tại trong hệ thống bị từ chối với mã 404")
        void unknownQrRejected() {
            when(bookCopyRepository.findByBarcode(anyString())).thenReturn(Optional.empty());
            assertBusinessError(catchEx(() -> bookCopyService.getCopyByBarcode("XYZ-000")),
                    HttpStatus.NOT_FOUND, "không tương ứng");
        }

        @Test
        @DisplayName("TC-10: QR rỗng hoặc không đọc được nội dung bị từ chối với mã 400")
        void blankQrRejected() {
            assertBusinessError(catchEx(() -> bookCopyService.getCopyByBarcode("   ")),
                    HttpStatus.BAD_REQUEST, "không hợp lệ");
            verifyNoInteractions(bookCopyRepository);
        }

        @Test
        @DisplayName("TC-06: Thêm bản sao sinh mã định danh dạng B{mã sách}-XXXXXX, không trùng, trạng thái Sẵn sàng")
        void addCopiesGeneratesUniqueCodes() {
            when(bookRepository.findById(12)).thenReturn(Optional.of(book(12, "Cấu trúc dữ liệu")));
            when(bookCopyRepository.existsByBarcode(anyString())).thenReturn(true, false, false, false);
            when(bookCopyRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

            List<BookCopyResponse> created = bookCopyService.addCopies(12, 3);

            assertThat(created).hasSize(3);
            assertThat(created).allSatisfy(c -> {
                assertThat(c.getBarcode()).matches("B12-[0-9A-Z]{6}");
                assertThat(c.getStatus()).isEqualTo(BookCopyStatus.AVAILABLE);
            });
            assertThat(created).extracting(BookCopyResponse::getBarcode).doesNotHaveDuplicates();
            verify(bookCopyRepository, atLeast(4)).existsByBarcode(anyString());
        }
    }

    @Nested
    @DisplayName("Mã QR thẻ thư viện")
    class LibraryCard {
        @Test
        @DisplayName("TC-07: Độc giả có tài khoản được cấp mã thẻ LIB-{năm cấp}-{mã độc giả}; khách vãng lai không có thẻ; mã đã có không bị thay")
        void cardNumberAssignedOnlyForAccounts() {
            CustomerEntity member = CustomerEntity.builder().fullName("A").phone("0901").user(new UserEntity()).build();
            member.setId(15);
            member.assignLibraryCardNoIfMissing();
            assertThat(member.getLibraryCardNo()).isEqualTo("LIB-" + java.time.Year.now().getValue() + "-00015");
            assertThat(CustomerEntity.generateLibraryCardNo(15, 2026)).isEqualTo("LIB-2026-00015");

            String first = member.getLibraryCardNo();
            member.assignLibraryCardNoIfMissing();
            assertThat(member.getLibraryCardNo()).isEqualTo(first);

            CustomerEntity guest = CustomerEntity.builder().fullName("B").phone("0902").build();
            guest.setId(16);
            guest.assignLibraryCardNoIfMissing();
            assertThat(guest.getLibraryCardNo()).isNull();
        }
    }

    // ------------------------------------------------------------------ Mượn sách

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Kiểm tra bản sao khi mượn bằng QR")
    class BorrowValidation {
        @Mock CustomerRepository customerRepository;
        @Mock BookCopyRepository bookCopyRepository;
        @Mock BorrowOrderDetailRepository borrowOrderDetailRepository;
        @Mock ReservationRepository reservationRepository;
        @InjectMocks AdminBorrowHelper helper;

        @Test
        @DisplayName("TC-42: Bản sao Giữ chỗ chỉ được mượn tại quầy bởi đúng người đã được thông báo giữ chỗ (QT-04)")
        void reservedCopyOnlyForNotifiedHolder() {
            BookCopyEntity reserved = copy(1, "B1-AAAAAA", BookCopyStatus.RESERVED);
            when(bookCopyRepository.findByBarcodeForUpdate("B1-AAAAAA")).thenReturn(Optional.of(reserved));
            CustomerEntity holder = CustomerEntity.builder().fullName("Người giữ chỗ").phone("0901").build();
            holder.setId(5);
            CustomerEntity other = CustomerEntity.builder().fullName("Người khác").phone("0902").build();
            other.setId(6);
            when(reservationRepository.existsByCustomerIdAndBookIdAndStatus(5, 1, ReservationStatus.NOTIFIED)).thenReturn(true);
            when(reservationRepository.existsByCustomerIdAndBookIdAndStatus(6, 1, ReservationStatus.NOTIFIED)).thenReturn(false);

            assertBusinessError(catchEx(() -> helper.validateAndGetBookCopies(List.of("B1-AAAAAA"), new BigDecimal[1], other)),
                    HttpStatus.BAD_REQUEST, "không sẵn sàng để mượn");
            assertThat(helper.validateAndGetBookCopies(List.of("B1-AAAAAA"), new BigDecimal[1], holder)).containsExactly(reserved);

            // Khi lập phiếu, lượt đặt giữ đã được thông báo chuyển sang Hoàn tất và bản sao sang Đang mượn
            ReservationEntity reservation = ReservationEntity.builder().customer(holder).status(ReservationStatus.NOTIFIED).build();
            when(reservationRepository.findByCustomerIdAndBookId(5, 1)).thenReturn(List.of(reservation));
            BorrowOrderEntity o = BorrowOrderEntity.builder().orderCode("BO-X").customer(holder).build();
            helper.processBookCopiesForOrder(List.of(reserved), o, RENTAL);
            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.COMPLETED);
            assertThat(reserved.getStatus()).isEqualTo(BookCopyStatus.BORROWED);
        }

        @Test
        @DisplayName("TC-11: Mượn bản sao đang Sẵn sàng được chấp nhận, cộng đúng tiền cọc")
        void availableCopiesAccepted() {
            when(bookCopyRepository.findByBarcodeForUpdate("B1-AAAAAA")).thenReturn(Optional.of(copy(1, "B1-AAAAAA", BookCopyStatus.AVAILABLE)));
            when(bookCopyRepository.findByBarcodeForUpdate("B1-BBBBBB")).thenReturn(Optional.of(copy(2, "B1-BBBBBB", BookCopyStatus.AVAILABLE)));
            BigDecimal[] deposit = new BigDecimal[1];

            List<BookCopyEntity> copies = helper.validateAndGetBookCopies(List.of("b1-aaaaaa", "B1-BBBBBB"), deposit);

            assertThat(copies).extracting(BookCopyEntity::getId).containsExactly(1, 2);
            assertThat(deposit[0]).isEqualByComparingTo("100000");
        }

        @Test
        @DisplayName("TC-12: Mượn bản sao đang được người khác mượn bị từ chối")
        void borrowedCopyRejected() {
            when(bookCopyRepository.findByBarcodeForUpdate("B1-AAAAAA")).thenReturn(Optional.of(copy(1, "B1-AAAAAA", BookCopyStatus.BORROWED)));
            assertBusinessError(catchEx(() -> helper.validateAndGetBookCopies(List.of("B1-AAAAAA"), new BigDecimal[1])),
                    HttpStatus.BAD_REQUEST, "không sẵn sàng");
        }

        @Test
        @DisplayName("TC-13: Mượn bản sao đã báo mất/hư hỏng bị từ chối")
        void lostCopyRejected() {
            when(bookCopyRepository.findByBarcodeForUpdate("B1-AAAAAA")).thenReturn(Optional.of(copy(1, "B1-AAAAAA", BookCopyStatus.LOST)));
            assertBusinessError(catchEx(() -> helper.validateAndGetBookCopies(List.of("B1-AAAAAA"), new BigDecimal[1])),
                    HttpStatus.BAD_REQUEST, "LOST");
        }

        @Test
        @DisplayName("TC-14: Quét trùng một bản sao hai lần trong cùng phiếu bị từ chối")
        void duplicateScanRejected() {
            when(bookCopyRepository.findByBarcodeForUpdate("B1-AAAAAA")).thenReturn(Optional.of(copy(1, "B1-AAAAAA", BookCopyStatus.AVAILABLE)));
            assertBusinessError(catchEx(() -> helper.validateAndGetBookCopies(List.of("B1-AAAAAA", " b1-aaaaaa"), new BigDecimal[1])),
                    HttpStatus.BAD_REQUEST, "quét trùng");
        }

        @Test
        @DisplayName("TC-15: Mã QR không tồn tại khi mượn bị từ chối với mã 404")
        void unknownCopyRejected() {
            when(bookCopyRepository.findByBarcodeForUpdate(anyString())).thenReturn(Optional.empty());
            assertBusinessError(catchEx(() -> helper.validateAndGetBookCopies(List.of("B9-ZZZZZZ"), new BigDecimal[1])),
                    HttpStatus.NOT_FOUND, "B9-ZZZZZZ");
        }

        @Test
        @DisplayName("TC-17: Ghi nhận mượn chuyển bản sao sang Đang mượn và tạo chi tiết phiếu")
        void processCopiesMarksBorrowed() {
            BookCopyEntity c = copy(1, "B1-AAAAAA", BookCopyStatus.AVAILABLE);
            BorrowOrderEntity o = order(5, BorrowOrderStatus.BORROWED, LocalDate.now().plusDays(7));

            helper.processBookCopiesForOrder(List.of(c), o, RENTAL);

            assertThat(c.getStatus()).isEqualTo(BookCopyStatus.BORROWED);
            ArgumentCaptor<BorrowOrderDetailEntity> captor = ArgumentCaptor.forClass(BorrowOrderDetailEntity.class);
            verify(borrowOrderDetailRepository).save(captor.capture());
            assertThat(captor.getValue().getStatus()).isEqualTo(BorrowOrderDetailStatus.BORROWING);
            assertThat(captor.getValue().getBookCopy()).isSameAs(c);
            assertThat(captor.getValue().getDepositPrice()).isEqualByComparingTo(DEPOSIT);
        }
    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Tạo phiếu mượn và tra cứu phiếu theo QR bản sao")
    class BorrowService {
        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock BorrowOrderDetailRepository borrowOrderDetailRepository;
        @Mock FeeCalculatorService feeCalculatorService;
        @Mock SystemLogService systemLogService;
        @Mock CacheInvalidationService cacheInvalidationService;
        @Mock BookCopyRepository bookCopyRepository;
        @Mock AdminBorrowHelper adminBorrowHelper;
        @Mock library.service.EmailService emailService;
        @Mock library.service.NotificationService notificationService;
        @InjectMocks AdminBorrowServiceImpl service;

        private void policyMaxBooks(int max) {
            BorrowingPolicyEntity policy = BorrowingPolicyEntity.builder().maxBooks(max).build();
            when(feeCalculatorService.getActivePolicy()).thenReturn(policy);
        }

        @Test
        @DisplayName("TC-16: Số bản sao vượt hạn mức chính sách mượn bị từ chối")
        void overLimitRejected() {
            policyMaxBooks(2);
            when(adminBorrowHelper.getOrCreateCustomer(any(), any(), any())).thenReturn(CustomerEntity.builder().phone("0900").build());
            AdminCreateBorrowOrderRequest req = AdminCreateBorrowOrderRequest.builder()
                    .phone("0900").bookBarcodes(List.of("A", "B", "C")).dueDate(LocalDate.now().plusDays(7)).build();

            assertBusinessError(catchEx(() -> service.createBorrowOrder(req)), HttpStatus.BAD_REQUEST, "không được vượt quá 2");
            verify(borrowOrderRepository, never()).save(any());
        }

        @Test
        @DisplayName("TC-29: Độc giả đang mượn 4 cuốn, mượn thêm 2 cuốn khi hạn mức là 5 bị từ chối (QT-09)")
        void limitCountsActiveOrders() {
            policyMaxBooks(5);
            CustomerEntity customer = CustomerEntity.builder().phone("0900").build();
            customer.setId(7);
            when(adminBorrowHelper.getOrCreateCustomer(any(), any(), any())).thenReturn(customer);
            when(borrowOrderDetailRepository.countActiveCopiesByCustomerId(7)).thenReturn(4L);
            AdminCreateBorrowOrderRequest req = AdminCreateBorrowOrderRequest.builder()
                    .phone("0900").bookBarcodes(List.of("A", "B")).dueDate(LocalDate.now().plusDays(7)).build();

            assertBusinessError(catchEx(() -> service.createBorrowOrder(req)), HttpStatus.BAD_REQUEST, "không được vượt quá 5");
            verify(borrowOrderRepository, never()).save(any());
        }

        @Test
        @DisplayName("TC-17: Tạo phiếu mượn hợp lệ: phiếu ở trạng thái Đang mượn, có mã phiếu, tính phí thuê")
        void validBorrowCreatesOrder() {
            policyMaxBooks(5);
            CustomerEntity customer = CustomerEntity.builder().fullName("Nguyễn Văn A").phone("0900").libraryCardNo("LIB-2026-00001").build();
            when(adminBorrowHelper.getOrCreateCustomer(any(), any(), any())).thenReturn(customer);
            BookCopyEntity c = copy(1, "B1-AAAAAA", BookCopyStatus.AVAILABLE);
            when(adminBorrowHelper.validateAndGetBookCopies(anyList(), any(), any())).thenAnswer(inv -> {
                ((BigDecimal[]) inv.getArgument(1))[0] = DEPOSIT;
                return List.of(c);
            });
            when(adminBorrowHelper.processBookCopiesForOrder(anyList(), any(), any())).thenReturn(new String[]{"Lập trình Java", "Tác giả"});
            when(feeCalculatorService.calculateRentalFee(any(), any(), anyInt())).thenReturn(RENTAL);
            when(borrowOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            AdminBorrowOrderDto dto = service.createBorrowOrder(AdminCreateBorrowOrderRequest.builder()
                    .phone("LIB-2026-00001").bookBarcodes(List.of("B1-AAAAAA")).dueDate(LocalDate.now().plusDays(7)).build());

            ArgumentCaptor<BorrowOrderEntity> captor = ArgumentCaptor.forClass(BorrowOrderEntity.class);
            verify(borrowOrderRepository).save(captor.capture());
            BorrowOrderEntity saved = captor.getValue();
            assertThat(saved.getStatus()).isEqualTo(BorrowOrderStatus.BORROWED);
            assertThat(saved.getOrderCode()).startsWith("BO-");
            assertThat(saved.getTotalDeposit()).isEqualByComparingTo(DEPOSIT);
            assertThat(saved.getTotalFee()).isEqualByComparingTo(RENTAL);
            assertThat(dto.getCustomerCode()).isEqualTo("LIB-2026-00001");
            verify(adminBorrowHelper).processBookCopiesForOrder(eq(List.of(c)), same(saved), any());
        }

        @Test
        @DisplayName("Hình 2.3: Lập phiếu tại quầy xong thì gửi email xác nhận liệt kê các sách đã mượn")
        void counterBorrowSendsConfirmationEmail() {
            policyMaxBooks(5);
            CustomerEntity customer = CustomerEntity.builder().fullName("Nguyễn Văn A").phone("0900").email("a@lib.vn").build();
            when(adminBorrowHelper.getOrCreateCustomer(any(), any(), any())).thenReturn(customer);
            BookCopyEntity c1 = copy(1, "B1-AAAAAA", BookCopyStatus.AVAILABLE);
            BookCopyEntity c2 = copy(2, "B2-BBBBBB", BookCopyStatus.AVAILABLE);
            c2.getBook().setTitle("Cấu trúc dữ liệu");
            when(adminBorrowHelper.validateAndGetBookCopies(anyList(), any(), any())).thenAnswer(inv -> {
                ((BigDecimal[]) inv.getArgument(1))[0] = DEPOSIT;
                return List.of(c1, c2);
            });
            when(adminBorrowHelper.processBookCopiesForOrder(anyList(), any(), any())).thenReturn(new String[]{"Lập trình Java", "Tác giả"});
            when(feeCalculatorService.calculateRentalFee(any(), any(), anyInt())).thenReturn(RENTAL);
            when(borrowOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            service.createBorrowOrder(AdminCreateBorrowOrderRequest.builder()
                    .phone("0900").bookBarcodes(List.of("B1-AAAAAA", "B2-BBBBBB")).dueDate(LocalDate.now().plusDays(7)).build());

            verify(emailService).sendGuestBorrowConfirmationEmail(eq("a@lib.vn"), eq("Nguyễn Văn A"), startsWith("BO-"),
                    eq(LocalDate.now()), eq(LocalDate.now().plusDays(7)), eq("Lập trình Java; Cấu trúc dữ liệu"),
                    eq("Đang mượn"), any(), any());
        }

        @Test
        @DisplayName("TC-18: Quét QR bản sao đang mượn tìm đúng phiếu mượn đang hoạt động")
        void lookupActiveOrderByCopy() {
            BookCopyEntity c = copy(3, "B1-CCCCCC", BookCopyStatus.BORROWED);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.OVERDUE, LocalDate.now().minusDays(2));
            when(bookCopyRepository.findByBarcode("B1-CCCCCC")).thenReturn(Optional.of(c));
            when(borrowOrderDetailRepository.findFirstByBookCopyIdAndStatusOrderByIdDesc(3, BorrowOrderDetailStatus.BORROWING))
                    .thenReturn(Optional.of(detail(o, c, BorrowOrderDetailStatus.BORROWING)));

            CopyBorrowLookupDto res = service.findActiveOrderByCopyBarcode("b1-cccccc");

            assertThat(res.getOrderCode()).isEqualTo("BO-TEST9");
            assertThat(res.getBorrowOrderId()).isEqualTo(9);
            assertThat(res.getBookCopyId()).isEqualTo(3);
            assertThat(res.getCustomerName()).isEqualTo("Nguyễn Văn A");
        }

        @Test
        @DisplayName("TC-19: Quét QR bản sao không có trong phiếu đang mượn nào bị từ chối")
        void lookupCopyNotBorrowed() {
            when(bookCopyRepository.findByBarcode("B1-CCCCCC")).thenReturn(Optional.of(copy(3, "B1-CCCCCC", BookCopyStatus.AVAILABLE)));
            when(borrowOrderDetailRepository.findFirstByBookCopyIdAndStatusOrderByIdDesc(anyInt(), any())).thenReturn(Optional.empty());

            assertBusinessError(catchEx(() -> service.findActiveOrderByCopyBarcode("B1-CCCCCC")),
                    HttpStatus.BAD_REQUEST, "không được ghi nhận đang mượn");
        }

        @Test
        @DisplayName("TC-20: Quét QR không tồn tại khi trả sách bị từ chối với mã 404")
        void lookupUnknownQr() {
            when(bookCopyRepository.findByBarcode(anyString())).thenReturn(Optional.empty());
            assertBusinessError(catchEx(() -> service.findActiveOrderByCopyBarcode("ABC")), HttpStatus.NOT_FOUND, "ABC");
        }

        @Test
        @DisplayName("TC-21: Bản sao thuộc phiếu chưa giao sách (chờ lấy) không được trả")
        void lookupOrderNotActive() {
            BookCopyEntity c = copy(3, "B1-CCCCCC", BookCopyStatus.RESERVED);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.READY, LocalDate.now().plusDays(5));
            when(bookCopyRepository.findByBarcode("B1-CCCCCC")).thenReturn(Optional.of(c));
            when(borrowOrderDetailRepository.findFirstByBookCopyIdAndStatusOrderByIdDesc(anyInt(), any()))
                    .thenReturn(Optional.of(detail(o, c, BorrowOrderDetailStatus.BORROWING)));

            assertBusinessError(catchEx(() -> service.findActiveOrderByCopyBarcode("B1-CCCCCC")),
                    HttpStatus.BAD_REQUEST, "BO-TEST9");
        }
    }

    // ------------------------------------------------------------------ Trả sách

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Ghi nhận trả sách")
    class ReturnService {
        @Mock BookReturnRepository bookReturnRepository;
        @Mock BookCopyRepository bookCopyRepository;
        @Mock FeeCalculatorService feeCalculatorService;
        @Mock CacheInvalidationService cacheInvalidationService;
        @Mock BookReturnMapper bookReturnMapper;
        @Mock BookReturnValidationHelper validationHelper;
        @Mock BookReturnPaymentHelper paymentHelper;
        @InjectMocks BookReturnServiceImpl service;

        private AdminReturnBookRequestDto request(int orderId, int copyId, ConditionStatus condition) {
            BookReturnDetailRequestDto d = new BookReturnDetailRequestDto();
            d.setBookCopyId(copyId);
            d.setConditionStatus(condition);
            AdminReturnBookRequestDto req = new AdminReturnBookRequestDto();
            req.setBorrowOrderId(orderId);
            req.setDetails(new ArrayList<>(List.of(d)));
            return req;
        }

        @Test
        @DisplayName("TC-22: Trả đúng hạn, sách bình thường: không phát sinh phí, cập nhật trạng thái ngay")
        void onTimeNormalReturn() {
            BookCopyEntity c = copy(3, "B1-CCCCCC", BookCopyStatus.BORROWED);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.BORROWED, LocalDate.now().plusDays(3));
            detail(o, c, BorrowOrderDetailStatus.BORROWING);
            when(validationHelper.validateAndGetBorrowOrder(9)).thenReturn(o);
            when(bookCopyRepository.findById(3)).thenReturn(Optional.of(c));
            when(feeCalculatorService.calculateDamageFee(any(), eq(ConditionStatus.NORMAL))).thenReturn(BigDecimal.ZERO);

            service.returnBooks(request(9, 3, ConditionStatus.NORMAL), "librarian@lib.vn");

            verify(feeCalculatorService, never()).calculateOverdueFee(any(), any());
            verify(paymentHelper).applyImmediateReturnStatuses(same(o), anyList(), eq(List.of(c)), anyList());
            verify(paymentHelper).createFineRecord(argThat(f -> f.signum() == 0), same(o), any(), eq(false), any());
        }

        @Test
        @DisplayName("TC-23: Trả quá hạn: tính phí trễ hạn theo số ngày quá hạn")
        void overdueReturnChargesFine() {
            BookCopyEntity c = copy(3, "B1-CCCCCC", BookCopyStatus.BORROWED);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.OVERDUE, LocalDate.now().minusDays(20));
            detail(o, c, BorrowOrderDetailStatus.BORROWING);
            when(validationHelper.validateAndGetBorrowOrder(9)).thenReturn(o);
            when(bookCopyRepository.findById(3)).thenReturn(Optional.of(c));
            when(feeCalculatorService.calculateDamageFee(any(), any())).thenReturn(BigDecimal.ZERO);
            when(feeCalculatorService.calculateOverdueFee(any(), any())).thenReturn(new BigDecimal("100000"));

            service.returnBooks(request(9, 3, ConditionStatus.NORMAL), "librarian@lib.vn");

            ArgumentCaptor<BookReturnEntity> captor = ArgumentCaptor.forClass(BookReturnEntity.class);
            verify(bookReturnRepository).save(captor.capture());
            assertThat(captor.getValue().getOverdueDays()).isEqualTo(20);
            assertThat(captor.getValue().getTotalFineAmount()).isEqualByComparingTo("100000");
            // 10.000 thuê + 100.000 phạt - 50.000 cọc > 0: chờ thanh toán, chưa cập nhật trạng thái
            verify(paymentHelper, never()).applyImmediateReturnStatuses(any(), any(), any(), any());
            verify(paymentHelper).createFineRecord(any(), same(o), any(), eq(true), any());
        }

        @Test
        @DisplayName("TC-24: Trả một bản sao đã được trả trước đó bị từ chối")
        void alreadyReturnedRejected() {
            BookCopyEntity c = copy(3, "B1-CCCCCC", BookCopyStatus.AVAILABLE);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.PARTIALLY_RETURNED, LocalDate.now().plusDays(3));
            detail(o, c, BorrowOrderDetailStatus.RETURNED);
            when(validationHelper.validateAndGetBorrowOrder(9)).thenReturn(o);
            when(bookCopyRepository.findById(3)).thenReturn(Optional.of(c));

            assertBusinessError(catchEx(() -> service.returnBooks(request(9, 3, ConditionStatus.NORMAL), "librarian@lib.vn")),
                    HttpStatus.BAD_REQUEST, "đã được trả");
            verify(bookReturnRepository, never()).save(any());
        }

        @Test
        @DisplayName("TC-25: Trả bản sao không thuộc phiếu mượn bị từ chối")
        void copyNotInOrderRejected() {
            BookCopyEntity other = copy(4, "B1-DDDDDD", BookCopyStatus.BORROWED);
            BorrowOrderEntity o = order(9, BorrowOrderStatus.BORROWED, LocalDate.now().plusDays(3));
            detail(o, copy(3, "B1-CCCCCC", BookCopyStatus.BORROWED), BorrowOrderDetailStatus.BORROWING);
            when(validationHelper.validateAndGetBorrowOrder(9)).thenReturn(o);
            when(bookCopyRepository.findById(4)).thenReturn(Optional.of(other));

            assertBusinessError(catchEx(() -> service.returnBooks(request(9, 4, ConditionStatus.NORMAL), "librarian@lib.vn")),
                    HttpStatus.NOT_FOUND, "trong phiếu mượn");
        }
    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    @MockitoSettings(strictness = Strictness.LENIENT)
    @DisplayName("Trạng thái phiếu và cập nhật sau khi trả")
    class ReturnStatus {
        @Mock BorrowOrderRepository borrowOrderRepository;
        @Mock UserRepository userRepository;
        @Mock AssistantRepository assistantRepository;
        @InjectMocks BookReturnValidationHelper validationHelper;

        @Test
        @DisplayName("TC-26: Phiếu đã trả xong không thể ghi nhận trả thêm")
        void returnedOrderRejected() {
            when(borrowOrderRepository.findById(9)).thenReturn(Optional.of(order(9, BorrowOrderStatus.RETURNED, LocalDate.now())));
            assertBusinessError(catchEx(() -> validationHelper.validateAndGetBorrowOrder(9)),
                    HttpStatus.BAD_REQUEST, "không ở trạng thái");
        }

        @Test
        @DisplayName("TC-27: Trả đủ sách chuyển bản sao về Sẵn sàng và phiếu về Đã trả; trả thiếu chuyển Trả một phần")
        void statusesUpdatedAfterReturn() {
            FineRepository fineRepository = mock(FineRepository.class);
            BorrowOrderDetailRepository detailRepository = mock(BorrowOrderDetailRepository.class);
            BookCopyRepository copyRepository = mock(BookCopyRepository.class);
            BookReturnPaymentHelper helper = new BookReturnPaymentHelper(fineRepository, detailRepository, copyRepository, borrowOrderRepository,
                    mock(ReservationRepository.class), mock(library.service.EmailService.class));

            BorrowOrderEntity o = order(9, BorrowOrderStatus.BORROWED, LocalDate.now().plusDays(3));
            BookCopyEntity c1 = copy(1, "B1-AAAAAA", BookCopyStatus.BORROWED);
            BookCopyEntity c2 = copy(2, "B1-BBBBBB", BookCopyStatus.BORROWED);
            BorrowOrderDetailEntity d1 = detail(o, c1, BorrowOrderDetailStatus.BORROWING);
            BorrowOrderDetailEntity d2 = detail(o, c2, BorrowOrderDetailStatus.BORROWING);
            BookReturnDetailEntity r1 = BookReturnDetailEntity.builder().bookCopy(c1).conditionStatus(ConditionStatus.NORMAL).build();
            BookReturnDetailEntity r2 = BookReturnDetailEntity.builder().bookCopy(c2).conditionStatus(ConditionStatus.DAMAGED).build();

            helper.applyImmediateReturnStatuses(o, List.of(r1), List.of(c1), List.of(d1));
            assertThat(c1.getStatus()).isEqualTo(BookCopyStatus.AVAILABLE);
            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.PARTIALLY_RETURNED);

            helper.applyImmediateReturnStatuses(o, List.of(r2), List.of(c2), List.of(d2));
            assertThat(c2.getStatus()).isEqualTo(BookCopyStatus.DAMAGED);
            assertThat(d2.getStatus()).isEqualTo(BorrowOrderDetailStatus.DAMAGED);
            assertThat(o.getStatus()).isEqualTo(BorrowOrderStatus.RETURNED);
            assertThat(o.getActualReturnDate()).isEqualTo(LocalDate.now());
        }

        @Test
        @DisplayName("QT-26: Trả sách bình thường khi có người đặt giữ thì bản sao chuyển sang Giữ chỗ")
        void normalReturnWithReservationBecomesReserved() {
            ReservationRepository reservationRepository = mock(ReservationRepository.class);
            library.service.EmailService emailService = mock(library.service.EmailService.class);
            BookReturnPaymentHelper helper = new BookReturnPaymentHelper(mock(FineRepository.class), mock(BorrowOrderDetailRepository.class),
                    mock(BookCopyRepository.class), borrowOrderRepository, reservationRepository, emailService);

            BorrowOrderEntity o = order(9, BorrowOrderStatus.BORROWED, LocalDate.now().plusDays(3));
            BookCopyEntity c1 = copy(1, "B1-AAAAAA", BookCopyStatus.BORROWED);
            BorrowOrderDetailEntity d1 = detail(o, c1, BorrowOrderDetailStatus.BORROWING);
            CustomerEntity waiting = CustomerEntity.builder().fullName("Trần B").email("b@example.com").build();
            ReservationEntity reservation = ReservationEntity.builder().customer(waiting).status(ReservationStatus.PENDING).build();
            when(reservationRepository.findFirstByBookIdAndStatusOrderByReservationDateAsc(any(), eq(ReservationStatus.PENDING)))
                    .thenReturn(Optional.of(reservation));

            BookReturnDetailEntity r1 = BookReturnDetailEntity.builder().bookCopy(c1).conditionStatus(ConditionStatus.NORMAL).build();
            helper.applyImmediateReturnStatuses(o, List.of(r1), List.of(c1), List.of(d1));

            assertThat(c1.getStatus()).isEqualTo(BookCopyStatus.RESERVED);
            assertThat(d1.getStatus()).isEqualTo(BorrowOrderDetailStatus.RETURNED);
            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.NOTIFIED);
            verify(emailService).sendReservationAvailableEmail(eq("b@example.com"), eq("Trần B"), any(), eq(LocalDate.now().plusDays(3)));
        }
    }

    private static Throwable catchEx(Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            return t;
        }
        throw new AssertionError("Expected an exception but none was thrown");
    }
}
