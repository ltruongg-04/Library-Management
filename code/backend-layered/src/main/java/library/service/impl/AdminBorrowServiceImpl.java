package library.service.impl;

import library.dto.admin.AdminBorrowOrderDto;
import library.entity.BorrowOrderDetailEntity;
import library.entity.BorrowOrderEntity;
import library.entity.BorrowOrderStatus;
import library.repository.BorrowOrderDetailRepository;
import library.repository.BorrowOrderRepository;
import library.service.AdminBorrowService;
import library.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminBorrowServiceImpl implements AdminBorrowService {

    private final BorrowOrderRepository borrowOrderRepository;
    private final BorrowOrderDetailRepository borrowOrderDetailRepository;
    private final library.repository.BorrowExtensionRepository borrowExtensionRepository;
    private final library.service.FeeCalculatorService feeCalculatorService;
    private final SystemLogService systemLogService;
    private final library.service.CacheInvalidationService cacheInvalidationService;
    private final library.mapper.AdminBorrowOrderMapper adminBorrowOrderMapper;
    private final library.repository.PaymentRepository paymentRepository;
    private final library.repository.BookCopyRepository bookCopyRepository;
    private final library.service.EmailService emailService;
    private final library.service.NotificationService notificationService;
    private final library.repository.ReservationRepository reservationRepository;
    
    // Helpers
    private final library.service.impl.helper.AdminBorrowHelper adminBorrowHelper;

    @Override
    @Transactional(readOnly = true)
    public List<AdminBorrowOrderDto> getAllBorrowOrders() {
        List<BorrowOrderEntity> orders = borrowOrderRepository.findAll();
        orders.sort((o1, o2) -> {
            if (o1.getCreatedAt() == null) return 1;
            if (o2.getCreatedAt() == null) return -1;
            return o2.getCreatedAt().compareTo(o1.getCreatedAt());
        });

        return orders.stream().map(adminBorrowOrderMapper::toAdminBorrowOrderDto).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminBorrowOrderDto> searchBorrowOrders(String status, String customerType, String keyword, int page, int size) {
        BorrowOrderStatus orderStatus = null;
        if (status != null && !status.trim().isEmpty() && !"ALL".equalsIgnoreCase(status.trim())) {
            try {
                orderStatus = BorrowOrderStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // Ignore invalid status filter
            }
        }
        String normalizedCustomerType = (customerType != null && !customerType.trim().isEmpty())
                ? customerType.trim().toUpperCase()
                : "ALL";
        String normalizedKeyword = (keyword != null && !keyword.trim().isEmpty())
                ? keyword.trim()
                : null;

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.max(size, 1));
        Page<BorrowOrderEntity> orderPage = borrowOrderRepository.searchBorrowOrders(
                orderStatus, normalizedCustomerType, normalizedKeyword, pageable);

        return orderPage.getContent().stream()
                .map(adminBorrowOrderMapper::toAdminBorrowOrderDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void updateBorrowStatus(String orderCode, BorrowOrderStatus newStatus) {
        BorrowOrderEntity order = borrowOrderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new library.common.exception.CustomBusinessException("Không tìm thấy phiếu mượn",
                        org.springframework.http.HttpStatus.NOT_FOUND));

        // Duyệt phiếu và giao sách phải đi qua đúng nghiệp vụ để kiểm tra trạng thái, cập nhật bản sao và thông báo (QT-13)
        if (newStatus == BorrowOrderStatus.READY && order.getStatus() == BorrowOrderStatus.PENDING) {
            approveBorrow(orderCode);
            return;
        }
        if (newStatus == BorrowOrderStatus.BORROWED && order.getStatus() == BorrowOrderStatus.READY) {
            confirmPickup(orderCode);
            return;
        }

        order.setStatus(newStatus);

        if (newStatus == BorrowOrderStatus.BORROWED) {
            order.setBorrowDate(LocalDate.now()); // Confirm pickup
        }

        if (newStatus == BorrowOrderStatus.RETURNED) {
            order.setActualReturnDate(LocalDate.now()); // Confirm return date
            
            // Tính lại phí thuê theo ngày thực tế mượn
            LocalDate feeStartDate = order.getBorrowDate() != null ? order.getBorrowDate() : order.getPickupDate();
            long actualDays = feeStartDate != null ? java.time.temporal.ChronoUnit.DAYS.between(feeStartDate, LocalDate.now()) : 1;
            if (actualDays <= 0) actualDays = 1;
            
            List<BorrowOrderDetailEntity> details = borrowOrderDetailRepository.findByBorrowOrderId(order.getId());
            java.math.BigDecimal rentalFeePerBook = feeCalculatorService.calculateRentalFee(feeStartDate, LocalDate.now(), 1);
            java.math.BigDecimal totalRentalFee = rentalFeePerBook.multiply(new java.math.BigDecimal(details.size()));
            
            for (BorrowOrderDetailEntity detail : details) {
                detail.setRentalFee(rentalFeePerBook);
            }
            order.setSubtotalFee(totalRentalFee);
            
            // Solidify penalty if overdue
            java.math.BigDecimal overdueFee = feeCalculatorService.calculateOverdueFee(order.getDueDate(), LocalDate.now());
            if (overdueFee.compareTo(java.math.BigDecimal.ZERO) > 0) {
                java.math.BigDecimal currentTotalFee = order.getTotalFee() != null ? order.getTotalFee() : (order.getSubtotalFee() != null ? order.getSubtotalFee() : java.math.BigDecimal.ZERO);
                order.setTotalFee(currentTotalFee.add(overdueFee));
            }
        }

        if (newStatus == BorrowOrderStatus.RETURNED || newStatus == BorrowOrderStatus.CANCELLED) {
            List<BorrowOrderDetailEntity> details = borrowOrderDetailRepository.findByBorrowOrderId(order.getId());
            for (BorrowOrderDetailEntity detail : details) {
                if (detail.getBookCopy() != null) {
                    library.entity.BookCopyEntity copy = detail.getBookCopy();
                    copy.setStatus(library.entity.BookCopyStatus.AVAILABLE);
                    // Saving copy might not be strictly necessary if it's cascade persisted or we
                    // use copyRepository,
                    // but it's managed so hibernate will update it.
                }
                if (newStatus == BorrowOrderStatus.RETURNED) {
                    detail.setStatus(library.entity.BorrowOrderDetailStatus.RETURNED);
                } else if (newStatus == BorrowOrderStatus.CANCELLED) {
                    detail.setStatus(library.entity.BorrowOrderDetailStatus.CANCELLED);
                }
            }
        }

        borrowOrderRepository.save(order);
        systemLogService.logAction("Cập nhật trạng thái đơn mượn", "Admin cập nhật đơn " + orderCode + " thành " + newStatus.name());
        cacheInvalidationService.evictBookCaches();
    }

    @Override
    @Transactional
    public void approveBorrow(String orderCode) {
        BorrowOrderEntity order = getOrder(orderCode);
        order.approve();
        borrowOrderRepository.save(order);
        notifyBorrowStatus(order, "Phiếu mượn đã được duyệt", "Sách đã sẵn sàng để lấy tại thư viện.", "READY", null);
        systemLogService.logAction("Duyệt phiếu mượn", "Admin duyệt phiếu mượn: " + orderCode);
        cacheInvalidationService.evictBookCaches();
    }

    @Override
    @Transactional
    public void rejectBorrow(String orderCode, String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new library.common.exception.CustomBusinessException("Lý do từ chối là bắt buộc",
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }

        BorrowOrderEntity order = getOrder(orderCode);
        order.reject();
        releaseCopies(order);
        borrowOrderRepository.save(order);
        notifyBorrowStatus(order, "Phiếu mượn đã bị từ chối", reason, "REJECTED", reason);
        systemLogService.logAction("Từ chối phiếu mượn", "Admin từ chối phiếu mượn: " + orderCode + ". Lý do: " + reason);
        cacheInvalidationService.evictBookCaches();
    }

    @Override
    @Transactional
    public void confirmPickup(String orderCode) {
        BorrowOrderEntity order = getOrder(orderCode);
        order.confirmPickup();
        for (BorrowOrderDetailEntity detail : borrowOrderDetailRepository.findByBorrowOrderId(order.getId())) {
            if (detail.getBookCopy() != null) {
                detail.getBookCopy().markBorrowed();
                bookCopyRepository.save(detail.getBookCopy());
            }
        }

        if (order.getCustomer() != null && order.getCustomer().isGuest()) {
            recordGuestCashDeposit(order);
        }

        borrowOrderRepository.save(order);
        notifyBorrowStatus(order, "Đã xác nhận giao sách", "Phiếu mượn đã chuyển sang trạng thái đang mượn.", "BORROWED", null);
        systemLogService.logAction("Xác nhận giao sách", "Admin xác nhận giao sách cho phiếu: " + orderCode);
        cacheInvalidationService.evictBookCaches();
    }

    @Override
    @Transactional(readOnly = true)
    public library.dto.admin.AdminBorrowOrderDetailDto getBorrowOrderDetail(String orderCode) {
        BorrowOrderEntity order = borrowOrderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new library.common.exception.CustomBusinessException("Không tìm thấy phiếu mượn",
                        org.springframework.http.HttpStatus.NOT_FOUND));

        return adminBorrowOrderMapper.toAdminBorrowOrderDetailDto(order);
    }

    @Override
    @Transactional
    public AdminBorrowOrderDto createBorrowOrder(library.dto.admin.AdminCreateBorrowOrderRequest request) {
        library.entity.CustomerEntity customer = adminBorrowHelper.getOrCreateCustomer(request.getPhone(), request.getFullName(), request.getEmail());

        int maxBooks = feeCalculatorService.getActivePolicy().getMaxBooks() != null ? feeCalculatorService.getActivePolicy().getMaxBooks() : 5;
        // QT-06, QT-07: hạn trả không ở quá khứ và thời gian mượn không vượt quá thời hạn mượn tối đa
        if (request.getDueDate() == null || request.getDueDate().isBefore(LocalDate.now())) {
            throw new library.common.exception.CustomBusinessException("Ngày hẹn trả phải từ hôm nay trở đi",
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        Integer policyMaxDays = feeCalculatorService.getActivePolicy().getMaxBorrowDays();
        int maxBorrowDays = policyMaxDays != null ? policyMaxDays : 14;
        long borrowDays = Math.max(1, java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), request.getDueDate()));
        if (borrowDays > maxBorrowDays) {
            throw new library.common.exception.CustomBusinessException(
                    "Thời gian mượn sách không được vượt quá " + maxBorrowDays + " ngày",
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }

        int requestedBooks = request.getBookBarcodes() != null ? request.getBookBarcodes().size() : 0;
        if (requestedBooks > maxBooks) {
            throw new library.common.exception.CustomBusinessException("Số sách mượn không được vượt quá " + maxBooks + " quyển",
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        // QT-09: cộng cả số bản sao độc giả đang giữ trên các phiếu còn hiệu lực
        long activeBooks = customer.getId() != null ? borrowOrderDetailRepository.countActiveCopiesByCustomerId(customer.getId()) : 0;
        if (activeBooks + requestedBooks > maxBooks) {
            throw new library.common.exception.CustomBusinessException(
                    "Độc giả đang mượn " + activeBooks + " quyển, tổng số sách mượn không được vượt quá " + maxBooks + " quyển",
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }

        java.math.BigDecimal[] depositRef = new java.math.BigDecimal[1];
        java.util.List<library.entity.BookCopyEntity> copiesToBorrow = adminBorrowHelper.validateAndGetBookCopies(request.getBookBarcodes(), depositRef, customer);
        java.math.BigDecimal totalDeposit = depositRef[0];

        String orderCode = "BO-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        // Tính phí thuê dựa trên ngày mượn đến ngày hẹn trả
        int numberOfBooks = copiesToBorrow.size();
        java.math.BigDecimal totalRentalFee = feeCalculatorService.calculateRentalFee(LocalDate.now(), request.getDueDate(), numberOfBooks);

        BorrowOrderEntity borrowOrder = BorrowOrderEntity.builder()
                .orderCode(orderCode)
                .customer(customer)
                .borrowDate(LocalDate.now())
                .pickupDate(LocalDate.now())
                .dueDate(request.getDueDate())
                .status(BorrowOrderStatus.BORROWED)
                .subtotalFee(totalRentalFee)
                .discountPercent(java.math.BigDecimal.ZERO)
                .discountAmount(java.math.BigDecimal.ZERO)
                .totalFee(totalRentalFee)
                .totalDeposit(totalDeposit)
                .build();

        BorrowOrderEntity savedOrder = borrowOrderRepository.save(borrowOrder);

        // Tính phí thuê per book = totalRentalFee / numberOfBooks
        java.math.BigDecimal rentalFeePerBook = feeCalculatorService.calculateRentalFee(LocalDate.now(), request.getDueDate(), 1);
        String[] bookInfos = adminBorrowHelper.processBookCopiesForOrder(copiesToBorrow, savedOrder, rentalFeePerBook);
        String firstBookTitle = bookInfos[0];
        String firstBookAuthor = bookInfos[1];

        systemLogService.logAction("Tạo đơn mượn", "Admin tạo đơn mượn: " + orderCode + " cho khách: " + customer.getPhone());
        cacheInvalidationService.evictBookCaches();
        sendCounterBorrowConfirmation(savedOrder, customer, copiesToBorrow, totalRentalFee, totalDeposit);

        return AdminBorrowOrderDto.builder()
                .id(savedOrder.getOrderCode())
                .customerName(customer.getFullName())
                .customerCode(customer.getLibraryCardNo() != null ? customer.getLibraryCardNo() : customer.getPhone())
                .bookTitle(firstBookTitle
                        + (copiesToBorrow.size() > 1 ? " (và " + (copiesToBorrow.size() - 1) + " sách khác)" : ""))
                .bookAuthor(firstBookAuthor)
                .borrowDate(savedOrder.getBorrowDate())
                .dueDate(savedOrder.getDueDate())
                .status(savedOrder.getStatus())
                .overdayCount(null)
                .build();
    }

    @Override
    public library.dto.admin.CopyBorrowLookupDto findActiveOrderByCopyBarcode(String barcode) {
        String code = library.common.utils.CopyCodeUtil.normalize(barcode);
        if (code.isEmpty()) {
            throw new library.common.exception.CustomBusinessException(library.common.constant.ErrorMessages.QR_CODE_INVALID,
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        library.entity.BookCopyEntity copy = bookCopyRepository.findByBarcode(code)
                .orElseThrow(() -> new library.common.exception.CustomBusinessException(
                        library.common.constant.ErrorMessages.QR_CODE_NOT_FOUND + code, org.springframework.http.HttpStatus.NOT_FOUND));

        BorrowOrderDetailEntity detail = borrowOrderDetailRepository
                .findFirstByBookCopyIdAndStatusOrderByIdDesc(copy.getId(), library.entity.BorrowOrderDetailStatus.BORROWING)
                .orElseThrow(() -> new library.common.exception.CustomBusinessException(
                        library.common.constant.ErrorMessages.QR_COPY_NOT_BORROWED + code, org.springframework.http.HttpStatus.BAD_REQUEST));

        BorrowOrderEntity order = detail.getBorrowOrder();
        if (!java.util.EnumSet.of(BorrowOrderStatus.BORROWED, BorrowOrderStatus.OVERDUE, BorrowOrderStatus.PARTIALLY_RETURNED,
                        BorrowOrderStatus.PENDING_RENEWAL)
                .contains(order.getStatus())) {
            throw new library.common.exception.CustomBusinessException(
                    library.common.constant.ErrorMessages.QR_ORDER_NOT_ACTIVE + order.getOrderCode(),
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }

        return library.dto.admin.CopyBorrowLookupDto.builder()
                .borrowOrderId(order.getId())
                .orderCode(order.getOrderCode())
                .orderStatus(order.getStatus())
                .bookCopyId(copy.getId())
                .barcode(copy.getBarcode())
                .bookTitle(copy.getBook() != null ? copy.getBook().getTitle() : null)
                .customerName(order.getCustomer() != null ? order.getCustomer().getFullName() : null)
                .dueDate(order.getDueDate())
                .build();
    }

    @Override
    @Transactional
    public void processRenewal(String orderCode, library.dto.admin.AdminRenewalRequestDto request) {
        BorrowOrderEntity order = borrowOrderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new library.common.exception.CustomBusinessException("Không tìm thấy phiếu mượn",
                        org.springframework.http.HttpStatus.NOT_FOUND));

        if (order.getStatus() != BorrowOrderStatus.PENDING_RENEWAL) {
            throw new library.common.exception.CustomBusinessException("Phiếu mượn không có yêu cầu gia hạn đang chờ duyệt",
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }

        library.entity.BorrowExtensionEntity extension = borrowExtensionRepository
                .findFirstByBorrowOrderIdAndStatusOrderByRequestedAtDesc(order.getId(), library.entity.BorrowExtensionStatus.PENDING)
                .orElseThrow(() -> new library.common.exception.CustomBusinessException("Không tìm thấy yêu cầu gia hạn đang chờ xử lý",
                        org.springframework.http.HttpStatus.NOT_FOUND));

        if (request.isApproved()) {
            // QT-16: trong lúc chờ duyệt có thể đã phát sinh người đặt giữ, nên kiểm tra lại trước khi duyệt
            boolean hasWaitingReservation = borrowOrderDetailRepository.findByBorrowOrderId(order.getId()).stream()
                    .filter(d -> d.getStatus() == library.entity.BorrowOrderDetailStatus.BORROWING && d.getBookCopy() != null)
                    .anyMatch(d -> reservationRepository.existsByBookIdAndStatus(d.getBookCopy().getBook().getId(),
                            library.entity.ReservationStatus.PENDING));
            if (hasWaitingReservation) {
                throw new library.common.exception.CustomBusinessException(
                        "Không thể duyệt gia hạn vì sách đang có người đặt giữ; hãy từ chối yêu cầu",
                        org.springframework.http.HttpStatus.BAD_REQUEST);
            }
            extension.approve();
            
            LocalDate requestedDate = extension.getRequestedAt().toLocalDate();
            LocalDate oldDueDate = order.getDueDate();
            // Phí gia hạn và phạt chỉ tính cho những cuốn còn đang mượn, ghi vào từng cuốn để được thu khi trả
            List<BorrowOrderDetailEntity> activeDetails = borrowOrderDetailRepository.findByBorrowOrderId(order.getId()).stream()
                    .filter(d -> d.getStatus() == library.entity.BorrowOrderDetailStatus.BORROWING)
                    .toList();
            java.math.BigDecimal bookCount = new java.math.BigDecimal(activeDetails.size());

            // QT-18: gia hạn khi đã quá hạn thì những ngày đã trễ vẫn bị phạt, tính cho từng cuốn (QT-22)
            if (oldDueDate != null && requestedDate.isAfter(oldDueDate)) {
                java.math.BigDecimal penaltyPerBook = feeCalculatorService.calculateOverdueFee(oldDueDate, requestedDate);
                if (penaltyPerBook.signum() > 0) {
                    activeDetails.forEach(d -> d.setCarriedLateFee(d.carriedLateFeeOrZero().add(penaltyPerBook)));
                    java.math.BigDecimal currentTotalFee = order.getTotalFee() != null ? order.getTotalFee()
                            : (order.getSubtotalFee() != null ? order.getSubtotalFee() : java.math.BigDecimal.ZERO);
                    order.setTotalFee(currentTotalFee.add(penaltyPerBook.multiply(bookCount)));
                }
            }

            // Phí thuê cho những ngày gia hạn, tính từ hạn trả cũ (còn hạn) hoặc từ ngày gia hạn (đã quá hạn)
            LocalDate baseDate = oldDueDate;
            if (baseDate == null || baseDate.isBefore(requestedDate)) {
                baseDate = requestedDate;
            }
            long extensionDays = java.time.temporal.ChronoUnit.DAYS.between(baseDate, extension.getRequestedDueDate());
            if (extensionDays > 0 && !activeDetails.isEmpty()) {
                java.math.BigDecimal extensionFeePerBook = feeCalculatorService.calculateRentalFee(baseDate, extension.getRequestedDueDate(), 1);
                activeDetails.forEach(d -> d.setExtensionFee(d.extensionFeeOrZero().add(extensionFeePerBook)));
                order.addExtensionFee(extensionFeePerBook.multiply(bookCount));
            }
            borrowOrderDetailRepository.saveAll(activeDetails);

            order.approveExtension(extension.getRequestedDueDate());
        } else {
            extension.reject(null);
            order.rejectExtensionRevertStatus();
        }

        borrowExtensionRepository.save(extension);
        borrowOrderRepository.save(order);
        notifyBorrowStatus(order,
                request.isApproved() ? "Yêu cầu gia hạn đã được duyệt" : "Yêu cầu gia hạn bị từ chối",
                request.isApproved() ? "Hạn trả mới: " + order.getDueDate() + "." : "Hạn trả giữ nguyên: " + order.getDueDate() + ".",
                order.getStatus().name(), null);
        systemLogService.logAction("Xử lý gia hạn đơn mượn", "Admin " + (request.isApproved() ? "duyệt" : "từ chối") + " gia hạn đơn " + orderCode);
        cacheInvalidationService.evictDashboardCaches();
    }

    private BorrowOrderEntity getOrder(String orderCode) {
        return borrowOrderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new library.common.exception.CustomBusinessException("Không tìm thấy phiếu mượn",
                        org.springframework.http.HttpStatus.NOT_FOUND));
    }

    private void releaseCopies(BorrowOrderEntity order) {
        for (BorrowOrderDetailEntity detail : borrowOrderDetailRepository.findByBorrowOrderId(order.getId())) {
            detail.cancel();
            borrowOrderDetailRepository.save(detail);
            if (detail.getBookCopy() != null) {
                detail.getBookCopy().release();
                bookCopyRepository.save(detail.getBookCopy());
            }
        }
    }

    private void recordGuestCashDeposit(BorrowOrderEntity order) {
        java.math.BigDecimal deposit = order.getTotalDeposit() != null ? order.getTotalDeposit() : java.math.BigDecimal.ZERO;
        if (deposit.compareTo(java.math.BigDecimal.ZERO) <= 0) {
            return;
        }

        boolean alreadyRecorded = paymentRepository.findByBorrowOrderIdAndPaymentStatus(order.getId(), library.entity.PaymentStatus.SUCCESS)
                .stream()
                .anyMatch(payment -> payment.getPaymentType() == library.entity.PaymentType.DEPOSIT
                        && payment.getPaymentMethod() == library.entity.PaymentMethod.CASH);
        if (alreadyRecorded) {
            return;
        }

        paymentRepository.save(library.entity.PaymentEntity.builder()
                .borrowOrder(order)
                .paymentMethod(library.entity.PaymentMethod.CASH)
                .transactionCode("CASH_DEPOSIT_" + order.getOrderCode())
                .amount(deposit)
                .paymentType(library.entity.PaymentType.DEPOSIT)
                .paymentStatus(library.entity.PaymentStatus.SUCCESS)
                .paymentDate(java.time.LocalDateTime.now())
                .build());
    }

    /**
     * Hình 2.3: sau khi tạo phiếu tại quầy, hệ thống gửi email xác nhận cho độc giả (và thông báo trong ứng dụng
     * nếu độc giả có tài khoản). Gửi ở bước cuối để chỉ gửi khi mọi bước trước đã thành công.
     */
    private void sendCounterBorrowConfirmation(BorrowOrderEntity order, library.entity.CustomerEntity customer,
            List<library.entity.BookCopyEntity> copies, java.math.BigDecimal rentalFee, java.math.BigDecimal deposit) {
        String bookTitles = copies.stream()
                .map(c -> c.getBook() != null && c.getBook().getTitle() != null ? c.getBook().getTitle() : c.getBarcode())
                .collect(Collectors.joining("; "));
        if (customer.getUser() != null) {
            notificationService.createForUser(customer.getUser(), "Đã lập phiếu mượn " + order.getOrderCode(),
                    "Bạn đã mượn: " + bookTitles + ". Hạn trả: " + order.getDueDate() + ".", "BORROW");
        }
        String toEmail = customer.getUser() != null && customer.getUser().getEmail() != null
                ? customer.getUser().getEmail()
                : customer.getEmail();
        if (toEmail == null || toEmail.isBlank()) {
            return;
        }
        java.text.NumberFormat currency = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.of("vi", "VN"));
        emailService.sendGuestBorrowConfirmationEmail(toEmail, customer.getFullName(), order.getOrderCode(),
                order.getPickupDate(), order.getDueDate(), bookTitles, "Đang mượn",
                currency.format(rentalFee != null ? rentalFee : java.math.BigDecimal.ZERO),
                currency.format(deposit != null ? deposit : java.math.BigDecimal.ZERO));
    }

    private void notifyBorrowStatus(BorrowOrderEntity order, String title, String content, String status, String reason) {
        if (order.getCustomer() == null) {
            return;
        }

        if (order.getCustomer().getUser() != null) {
            notificationService.createForUser(order.getCustomer().getUser(), title, content, "BORROW");
        }

        if (order.getCustomer().getUser() == null && order.getCustomer().getEmail() != null) {
            emailService.sendGuestBorrowStatusEmail(
                    order.getCustomer().getEmail(),
                    order.getCustomer().getFullName(),
                    order.getOrderCode(),
                    status,
                    reason);
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
