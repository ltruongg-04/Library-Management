package library.service.impl;

import jakarta.servlet.http.HttpServletRequest;
import library.common.constant.ErrorMessages;
import library.common.exception.CustomBusinessException;
import library.dto.borrow.BorrowRequestDto;
import library.dto.borrow.BorrowResponseDto;

import library.entity.*;
import library.repository.*;

import library.service.SystemLogService;
import library.service.VnPayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;


@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowOrderCommandServiceImpl implements library.service.BorrowOrderCommandService {

    private final BorrowOrderRepository borrowOrderRepository;
    private final BorrowOrderDetailRepository borrowOrderDetailRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final BookRepository bookRepository;
    private final BookCopyRepository bookCopyRepository;
    private final VnPayService vnPayService;
    private final library.repository.BorrowExtensionRepository borrowExtensionRepository;
    private final library.repository.ReservationRepository reservationRepository;

    private final SystemLogService systemLogService;
    private final library.service.CacheInvalidationService cacheInvalidationService;
    private final library.service.EmailService emailService;
    private final library.service.FeeCalculatorService feeCalculatorService;


    // Helpers
    private final library.service.impl.helper.BorrowOrderValidationHelper validationHelper;
    private final library.service.impl.helper.BorrowOrderPaymentHelper paymentHelper;

    private final library.service.AdminBorrowService adminBorrowService;
    private final library.config.ClientIpResolver clientIpResolver;

    @Override
    @Transactional
    public BorrowResponseDto createBorrowOrder(Integer userId, BorrowRequestDto request,
            HttpServletRequest httpRequest) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomBusinessException(ErrorMessages.NOT_FOUND_USER, HttpStatus.NOT_FOUND));

        // 1. Get or create customer profile
        CustomerEntity customer = getOrCreateCustomer(user);

        BookEntity book = bookRepository.findById(request.getBookId())
                .orElseThrow(() -> new CustomBusinessException(ErrorMessages.NOT_FOUND_BOOK, HttpStatus.NOT_FOUND));

        // 2. Validate dates and calculate fee
        validationHelper.validateBorrowDatesAndGetDays(request.getPickupDate(), request.getReturnDate());
        BigDecimal rentalFee = feeCalculatorService.calculateRentalFee(request.getPickupDate(), request.getReturnDate(), 1);

        // 3. QT-09: kiểm tra hạn mức số sách, rồi tạm giữ một bản sao
        validateBorrowLimit(customer, 1);
        BookCopyEntity availableCopy = reserveBookCopy(book.getId(), customer);

        // 4. Create Order and generate Response
        BorrowResponseDto response = processBorrowOrderCreation(
                customer, book, availableCopy, request.getPickupDate(), request.getReturnDate(), 
                rentalFee, request.getPaymentMethod(), httpRequest
        );

        systemLogService.logAction(user, "Mượn sách", "Người dùng " + user.getEmail() + " đã mượn sách: " + book.getTitle() + " (Mã đơn: " + response.getOrderCode() + ")");
        cacheInvalidationService.evictBookCaches();

        return response;
    }




    @Override
    @Transactional
    public BorrowResponseDto renewBorrowOrder(String orderCode, Integer userId,
            library.dto.borrow.BorrowExtensionRequestDto request, HttpServletRequest httpRequest) {
        BorrowOrderEntity order = borrowOrderRepository.findByOrderCodeAndCustomerUserId(orderCode, userId)
                .orElseThrow(() -> new CustomBusinessException(ErrorMessages.NOT_FOUND_BORROW_ORDER, HttpStatus.NOT_FOUND));

        validationHelper.validateRenewalConditions(order);
        int maxBorrowDays = feeCalculatorService.getActivePolicy().getMaxBorrowDays() != null
                ? feeCalculatorService.getActivePolicy().getMaxBorrowDays()
                : 14;
        if (request.getDurationInDays() > maxBorrowDays) {
            throw new CustomBusinessException("Thời gian gia hạn không được vượt quá " + maxBorrowDays + " ngày", HttpStatus.BAD_REQUEST);
        }

        // Determine base date for extension and calculate overdue penalty
        LocalDate baseDate = order.getDueDate();
        long overdueDaysForPenalty = 0;
        if (order.getStatus() == BorrowOrderStatus.OVERDUE || baseDate == null || baseDate.isBefore(LocalDate.now())) {
            if (baseDate != null) {
                overdueDaysForPenalty = java.time.temporal.ChronoUnit.DAYS.between(baseDate, LocalDate.now());
            }
            baseDate = LocalDate.now();
        }

        // CN-DG04, CN-TT08: tạo yêu cầu gia hạn và chuyển phiếu sang Chờ gia hạn, chờ thủ thư duyệt
        createBorrowExtension(order, baseDate.plusDays(request.getDurationInDays()));
        order.requestExtension();
        borrowOrderRepository.save(order);

        systemLogService.logAction("Yêu cầu gia hạn", "Người dùng yêu cầu gia hạn đơn mượn: " + order.getOrderCode() + " thêm " + request.getDurationInDays() + " ngày.");
        cacheInvalidationService.evictDashboardCaches();

        return BorrowResponseDto.builder()
                .orderCode(order.getOrderCode())
                .paymentUrl(null)
                .build();
    }





    @Override
    @Transactional
    public BorrowResponseDto createGuestBorrowOrder(library.dto.borrow.GuestBorrowRequestDto request,
            HttpServletRequest httpRequest) {
        // Người gửi chưa xác minh SĐT nên chỉ được dùng hồ sơ cũ, không được sửa: đổi email ở đây
        // sẽ cho phép xem các phiếu của chủ SĐT qua luồng tra cứu bằng email + OTP
        CustomerEntity customer = customerRepository.findByPhone(request.getPhone()).orElse(null);
        if (customer == null) {
            customer = customerRepository.save(CustomerEntity.builder()
                    .user(null)
                    .fullName(request.getFullName() != null && !request.getFullName().trim().isEmpty() ? request.getFullName() : "Khách vãng lai")
                    .phone(request.getPhone())
                    .email(request.getEmail())
                    .address("Chưa cập nhật")
                    .build());
        } else if (customer.getUser() != null) {
            throw new CustomBusinessException("Số điện thoại này đã gắn với một tài khoản. Vui lòng đăng nhập để mượn sách.", HttpStatus.CONFLICT);
        }

        BookEntity book = bookRepository.findById(request.getBookId())
                .orElseThrow(() -> new CustomBusinessException(ErrorMessages.NOT_FOUND_BOOK, HttpStatus.NOT_FOUND));

        // Validate dates
        validationHelper.validateBorrowDatesAndGetDays(request.getPickupDate(), request.getReturnDate());
        BigDecimal rentalFee = feeCalculatorService.calculateRentalFee(request.getPickupDate(), request.getReturnDate(), 1);

        // QT-09: kiểm tra hạn mức số sách, rồi tạm giữ một bản sao
        validateBorrowLimit(customer, 1);
        BookCopyEntity availableCopy = reserveBookCopy(book.getId(), customer);

        // Create Order and generate Response
        BorrowResponseDto response = processBorrowOrderCreation(
                customer, book, availableCopy, request.getPickupDate(), request.getReturnDate(), 
                rentalFee, request.getPaymentMethod(), httpRequest
        );

        systemLogService.logAction(
                library.common.constant.SystemLogConstants.ACTION_GUEST_CREATE_ORDER, 
                String.format(library.common.constant.SystemLogConstants.DETAIL_GUEST_ORDER_SUCCESS, customer.getFullName(), customer.getPhone(), response.getOrderCode())
        );
        cacheInvalidationService.evictBookCaches();

        // Gửi tới email trong hồ sơ, không gửi tới email chưa xác minh trong request
        if (customer.getEmail() != null && !customer.getEmail().trim().isEmpty()) {
            java.text.NumberFormat currencyFormatter = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.of("vi", "VN"));
            String formattedRentalFee = currencyFormatter.format(rentalFee);
            String formattedDepositPrice = currencyFormatter.format(book.getDepositPrice() != null ? book.getDepositPrice() : BigDecimal.ZERO);

            emailService.sendGuestBorrowConfirmationEmail(
                    customer.getEmail(),
                    customer.getFullName(),
                    response.getOrderCode(),
                    request.getPickupDate(),
                    request.getReturnDate(),
                    book.getTitle(),
                    "Chờ xử lý",
                    formattedRentalFee,
                    formattedDepositPrice
                );
        }

        return response;
    }



    @Override
    @Transactional
    public void cancelBorrowOrder(String orderCode, Integer userId) {
        BorrowOrderEntity borrowOrder = borrowOrderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new CustomBusinessException(ErrorMessages.NOT_FOUND_BORROW_ORDER, HttpStatus.NOT_FOUND));

        if (borrowOrder.getCustomer() == null || borrowOrder.getCustomer().getUser() == null || !borrowOrder.getCustomer().getUser().getId().equals(userId)) {
            throw new CustomBusinessException("Bạn không có quyền hủy phiếu mượn này", HttpStatus.FORBIDDEN);
        }

        borrowOrder.cancel();
        borrowOrderRepository.save(borrowOrder);

        java.util.List<BorrowOrderDetailEntity> details = borrowOrderDetailRepository.findByBorrowOrder(borrowOrder);
        for (BorrowOrderDetailEntity detail : details) {
            detail.cancel();
            borrowOrderDetailRepository.save(detail);

            BookCopyEntity copy = detail.getBookCopy();
            if (copy != null) {
                copy.release();
                bookCopyRepository.save(copy);
            }
        }
        cacheInvalidationService.evictBookCaches();
    }

    // --- Extracted Private Methods ---

    private BorrowResponseDto processBorrowOrderCreation(
            CustomerEntity customer, BookEntity book, BookCopyEntity availableCopy,
            LocalDate pickupDate, LocalDate returnDate, BigDecimal rentalFee,
            PaymentMethod paymentMethod, HttpServletRequest httpRequest) {

        String orderCode = "BO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        BigDecimal depositPrice = book.getDepositPrice() != null ? book.getDepositPrice() : BigDecimal.ZERO;

        BorrowOrderEntity borrowOrder = BorrowOrderEntity.builder()
                .orderCode(orderCode)
                .customer(customer)
                .pickupDate(pickupDate)
                .dueDate(returnDate)
                .status(BorrowOrderStatus.PENDING)
                .subtotalFee(rentalFee)
                .discountPercent(BigDecimal.ZERO)
                .discountAmount(BigDecimal.ZERO)
                .totalFee(rentalFee)
                .totalDeposit(depositPrice)
                .build();

        borrowOrder = borrowOrderRepository.save(borrowOrder);

        BorrowOrderDetailEntity orderDetail = BorrowOrderDetailEntity.builder()
                .borrowOrder(borrowOrder)
                .bookCopy(availableCopy)
                .rentalFee(rentalFee)
                .depositPrice(depositPrice)
                .status(BorrowOrderDetailStatus.BORROWING)
                .build();

        borrowOrderDetailRepository.save(orderDetail);

        PaymentEntity payment = paymentHelper.createDepositPayment(borrowOrder, depositPrice, paymentMethod);

        BorrowResponseDto.BorrowResponseDtoBuilder responseBuilder = BorrowResponseDto.builder()
                .id(borrowOrder.getId())
                .orderCode(borrowOrder.getOrderCode())
                .pickupDate(borrowOrder.getPickupDate())
                .dueDate(borrowOrder.getDueDate())
                .status(borrowOrder.getStatus())
                .totalDeposit(borrowOrder.getTotalDeposit())
                .paymentMethod(payment.getPaymentMethod())
                .paymentStatus(payment.getPaymentStatus());

        if (paymentMethod == PaymentMethod.VNPAY) {
            if (depositPrice.compareTo(BigDecimal.ZERO) > 0) {
                String ipAddress = clientIpResolver.resolve(httpRequest);
                String paymentUrl = vnPayService.createPaymentUrl(
                        payment.getTransactionCode(),
                        "Thanh toan dat coc don hang " + borrowOrder.getOrderCode(),
                        depositPrice,
                        ipAddress);
                responseBuilder.paymentUrl(paymentUrl);
                log.info("VNPay payment URL generated for orderCode={}", orderCode);
            } else {
                // Cọc bằng 0: createDepositPayment đã tạo giao dịch ở trạng thái Thành công, không cần chuyển trạng thái nữa
                responseBuilder.paymentStatus(PaymentStatus.SUCCESS);
                
                // Auto-approve the order since payment is technically "completed"
                try {
                    adminBorrowService.approveBorrow(orderCode);
                } catch (Exception e) {
                    log.error("Failed to auto-approve borrow order for 0 VND deposit", e);
                }
            }
        }

        return responseBuilder.build();
    }

    private CustomerEntity getOrCreateCustomer(UserEntity user) {
        return customerRepository.findByUserId(user.getId()).orElseGet(() -> {
            CustomerEntity newCustomer = CustomerEntity.builder()
                    .user(user)
                    .fullName(user.getFullName() != null ? user.getFullName() : "Chưa cập nhật")
                    .phone(user.getPhone() != null ? user.getPhone() : "0000000000")
                    .email(user.getEmail())
                    .address("Chưa cập nhật")
                    .build();
            return customerRepository.save(newCustomer);
        });
    }

    /** QT-09: tổng số bản sao trên mọi phiếu còn hiệu lực cộng số sắp mượn không vượt quá số sách mượn tối đa. */
    private void validateBorrowLimit(CustomerEntity customer, int newBooks) {
        Integer policyMax = feeCalculatorService.getActivePolicy().getMaxBooks();
        int maxBooks = policyMax != null ? policyMax : 5;
        long activeBooks = customer != null && customer.getId() != null
                ? borrowOrderDetailRepository.countActiveCopiesByCustomerId(customer.getId())
                : 0;
        if (activeBooks + newBooks > maxBooks) {
            throw new CustomBusinessException("Bạn đang mượn " + activeBooks + " quyển, tổng số sách mượn không được vượt quá "
                    + maxBooks + " quyển", HttpStatus.BAD_REQUEST);
        }
    }

    private BookCopyEntity reserveBookCopy(Integer bookId, CustomerEntity customer) {
        boolean hasNotifiedReservation = false;
        if (customer != null && customer.getId() != null) {
            hasNotifiedReservation = reservationRepository.existsByCustomerIdAndBookIdAndStatus(
                    customer.getId(), bookId, ReservationStatus.NOTIFIED);
        }

        BookCopyEntity availableCopy = null;

        if (hasNotifiedReservation) {
            availableCopy = bookCopyRepository.findFirstByBookIdAndStatus(bookId, BookCopyStatus.RESERVED);
            if (availableCopy != null) {
                java.util.List<ReservationEntity> reservations = reservationRepository.findByCustomerIdAndBookId(customer.getId(), bookId);
                for (ReservationEntity res : reservations) {
                    if (res.getStatus() == ReservationStatus.NOTIFIED) {
                        res.complete();
                        reservationRepository.save(res);
                        break;
                    }
                }
            }
        }

        if (availableCopy == null) {
            availableCopy = bookCopyRepository.findFirstByBookIdAndStatus(bookId, BookCopyStatus.AVAILABLE);
        }

        if (availableCopy == null) {
            throw new CustomBusinessException("Hiện không còn bản sao sách nào có thể mượn", HttpStatus.BAD_REQUEST);
        }

        // Tạm giữ bản sao cho phiếu online (Bảng 2.9)
        availableCopy.hold();
        return bookCopyRepository.save(availableCopy);
    }

    private void createBorrowExtension(BorrowOrderEntity order, LocalDate newDueDate) {
        BorrowExtensionEntity extension = BorrowExtensionEntity.builder()
                .borrowOrder(order)
                .requestedDueDate(newDueDate)
                .status(BorrowExtensionStatus.PENDING)
                .requestedAt(LocalDateTime.now())
                .build();
        borrowExtensionRepository.save(extension);
    }
}
