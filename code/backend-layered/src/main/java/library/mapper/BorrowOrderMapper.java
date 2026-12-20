package library.mapper;

import library.dto.borrow.BorrowOrderDetailResponseDto;
import library.dto.borrow.UserBorrowDetailDto;
import library.dto.borrow.UserBorrowHistoryDto;
import library.entity.*;
import library.repository.BookReturnRepository;
import library.repository.BorrowExtensionRepository;
import library.repository.PaymentRepository;
import library.service.FeeCalculatorService;
import library.service.FileStorageService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import java.util.ArrayList;
import java.util.List;


import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class BorrowOrderMapper {

    private final PaymentRepository paymentRepository;
    private final BorrowExtensionRepository borrowExtensionRepository;
    private final BookReturnRepository bookReturnRepository;
    private final FeeCalculatorService feeCalculatorService;
    private final FileStorageService fileStorageService;

    // ----- To UserBorrowHistoryDto -----
    public UserBorrowHistoryDto toUserBorrowHistoryDto(BorrowOrderEntity order) {
        if (order == null) return null;

        UserBorrowHistoryDto.UserBorrowHistoryDtoBuilder builder = UserBorrowHistoryDto.builder()
                .id(order.getId())
                .orderCode(order.getOrderCode())
                .status(resolveOrderStatus(order))
                .borrowDate(order.getBorrowDate())
                .pickupDate(order.getPickupDate())
                .dueDate(order.getDueDate())
                .totalDeposit(order.getTotalDeposit());

        if (order.getOrderDetails() != null && !order.getOrderDetails().isEmpty()) {
            BorrowOrderDetailEntity detail = order.getOrderDetails().get(0);
            BookEntity book = getBookFromDetail(detail);
            builder.bookTitle(getBookTitle(book))
                   .bookAuthor(getAuthorName(book))
                   .bookCoverImage(book != null ? fileStorageService.resolveFullUrl(book.getImageUrl()) : null);
        }

        return builder.build();
    }

    // ----- To UserBorrowDetailDto -----
    public UserBorrowDetailDto toUserBorrowDetailDto(BorrowOrderEntity order) {
        if (order == null) return null;

        UserBorrowDetailDto.UserBorrowDetailDtoBuilder builder = UserBorrowDetailDto.builder()
                .id(order.getId())
                .orderCode(order.getOrderCode())
                .status(resolveOrderStatus(order))
                .borrowDate(order.getBorrowDate())
                .pickupDate(order.getPickupDate())
                .dueDate(order.getDueDate())
                .totalDeposit(order.getTotalDeposit())
                .totalFee(order.getTotalFee());

        if (order.getOrderDetails() != null && !order.getOrderDetails().isEmpty()) {
            BorrowOrderDetailEntity detail = order.getOrderDetails().get(0);
            BookEntity book = getBookFromDetail(detail);
            builder.bookTitle(getBookTitle(book))
                   .bookAuthor(getAuthorName(book))
                   .bookCoverImage(book != null ? fileStorageService.resolveFullUrl(book.getImageUrl()) : null)
                   .bookDetailStatus(detail.getStatus() != null ? detail.getStatus().name() : "");
        }

        if (order.getDueDate() != null && LocalDate.now().isAfter(order.getDueDate())
                && order.getStatus() != BorrowOrderStatus.RETURNED && order.getStatus() != BorrowOrderStatus.CANCELLED) {
            long unreturnedBooksCount = order.getOrderDetails() != null ? order.getOrderDetails().stream()
                .filter(d -> d.getStatus() == BorrowOrderDetailStatus.BORROWING || d.getStatus() == BorrowOrderDetailStatus.OVERDUE)
                .count() : 0;
            BigDecimal lateFeePerBook = feeCalculatorService.calculateOverdueFee(order.getDueDate(), LocalDate.now());
            builder.lateFee(lateFeePerBook.multiply(new BigDecimal(unreturnedBooksCount)));
        } else {
            builder.lateFee(BigDecimal.ZERO);
        }

        return builder.build();
    }

    // ----- To BorrowOrderDetailResponseDto -----
    public BorrowOrderDetailResponseDto toBorrowOrderDetailResponseDto(BorrowOrderEntity order) {
        if (order == null) return null;

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd 'Tháng' MM, yyyy");
        java.text.NumberFormat currencyFormatter = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.of("vi", "VN"));

        String borrowDateStr = order.getBorrowDate() != null ? order.getBorrowDate().format(formatter)
                : (order.getCreatedAt() != null ? order.getCreatedAt().toLocalDate().format(formatter) : "");
        String dueDateStr = order.getDueDate() != null ? order.getDueDate().format(formatter) : "";
        String actualReturnDateStr = order.getActualReturnDate() != null ? order.getActualReturnDate().format(formatter) : null;
        String reminderDateStr = order.getDueDate() != null ? order.getDueDate().minusDays(1).format(formatter) : "";

        // Các khoản đã thu thêm (phí thuê trả trước, quyết toán khi trả sách) và đã hoàn lại cho độc giả
        BigDecimal totalPaidOnline = BigDecimal.ZERO;
        BigDecimal onlineDeposit = BigDecimal.ZERO;
        BigDecimal totalRefunded = BigDecimal.ZERO;
        List<PaymentEntity> successfulPayments = paymentRepository.findByBorrowOrderIdAndPaymentStatus(order.getId(), PaymentStatus.SUCCESS);
        for (PaymentEntity p : successfulPayments) {
            if (p.getPaymentType() == PaymentType.RENTAL_FEE || p.getPaymentType() == PaymentType.FINE) {
                totalPaidOnline = totalPaidOnline.add(p.getAmount());
            } else if (p.getPaymentType() == PaymentType.DEPOSIT) {
                onlineDeposit = onlineDeposit.add(p.getAmount());
            } else if (p.getPaymentType() == PaymentType.REFUND) {
                totalRefunded = totalRefunded.add(p.getAmount());
            }
        }

        // Phạt trễ hạn và tiền đền hư hỏng/mất được lưu ở các lượt trả sách, không nằm trong totalFee của phiếu
        BigDecimal returnFines = BigDecimal.ZERO;
        for (BookReturnEntity bookReturn : bookReturnRepository.findByBorrowOrderId(order.getId())) {
            if (bookReturn.getTotalFineAmount() != null) returnFines = returnFines.add(bookReturn.getTotalFineAmount());
        }

        BigDecimal storedLateFee = order.getTotalFee() != null && order.getSubtotalFee() != null
                ? order.getTotalFee().subtract(order.getSubtotalFee()) : BigDecimal.ZERO;
        if (storedLateFee.compareTo(BigDecimal.ZERO) < 0) storedLateFee = BigDecimal.ZERO;

        BigDecimal dynamicLateFee = calculatePendingLateFee(order);

        BigDecimal totalLateFee = storedLateFee.add(dynamicLateFee);
        String lateFeeFormatted = totalLateFee.compareTo(BigDecimal.ZERO) > 0 ? currencyFormatter.format(totalLateFee) : "0 đ";

        BigDecimal currentTotal = (order.getTotalFee() != null ? order.getTotalFee() : BigDecimal.ZERO).add(dynamicLateFee).add(returnFines);
        String rentalFeeFormatted = order.getSubtotalFee() != null ? currencyFormatter.format(order.getSubtotalFee()) : "0 đ";

        BigDecimal actualDepositHeld;
        if (order.getStatus() == BorrowOrderStatus.CANCELLED || order.getStatus() == BorrowOrderStatus.PENDING || order.getStatus() == BorrowOrderStatus.READY) {
            actualDepositHeld = onlineDeposit;
        } else {
            actualDepositHeld = order.getTotalDeposit() != null ? order.getTotalDeposit() : BigDecimal.ZERO;
        }

        if (order.getStatus() == BorrowOrderStatus.CANCELLED) {
            currentTotal = BigDecimal.ZERO;
            lateFeeFormatted = "0 đ";
            rentalFeeFormatted = "0 đ";
        }

        BigDecimal libraryHolds = actualDepositHeld.add(totalPaidOnline).subtract(totalRefunded);
        BigDecimal totalToDisplay = currentTotal.subtract(libraryHolds).max(BigDecimal.ZERO);

        BigDecimal settlementAmount;
        String settlementType;

        if (currentTotal.compareTo(libraryHolds) > 0) {
            settlementType = "COLLECT";
            settlementAmount = currentTotal.subtract(libraryHolds);
        } else if (currentTotal.compareTo(libraryHolds) < 0) {
            settlementType = "REFUND";
            settlementAmount = libraryHolds.subtract(currentTotal);
        } else {
            settlementType = "SETTLED";
            settlementAmount = BigDecimal.ZERO;
        }

        List<BorrowOrderDetailResponseDto.BookItemDto> bookItems = new ArrayList<>();
        if (order.getOrderDetails() != null) {
            for (BorrowOrderDetailEntity detail : order.getOrderDetails()) {
                BookEntity book = getBookFromDetail(detail);
                String bookStatus = detail.getStatus() != null ? detail.getStatus().name().toLowerCase() : "";
                if ("borrowing".equals(bookStatus)) bookStatus = "inUse";

                bookItems.add(BorrowOrderDetailResponseDto.BookItemDto.builder()
                        .title(getBookTitle(book))
                        .author(getAuthorName(book))
                        .status(bookStatus)
                        .imgSrc(book != null ? fileStorageService.resolveFullUrl(book.getImageUrl()) : null)
                        .bookId(book != null ? book.getId() : null)
                        .barcode(detail.getBookCopy() != null ? detail.getBookCopy().getBarcode() : null)
                        .build());
            }
        }

        List<BorrowOrderDetailResponseDto.ExtensionItemDto> extensions = new ArrayList<>();
        for (BorrowExtensionEntity ext : borrowExtensionRepository.findByBorrowOrderIdAndStatusOrderByApprovedAtAsc(order.getId(), BorrowExtensionStatus.APPROVED)) {
            extensions.add(BorrowOrderDetailResponseDto.ExtensionItemDto.builder()
                    .approvedDate(ext.getApprovedAt() != null ? ext.getApprovedAt().toLocalDate().format(formatter)
                            : (ext.getRequestedAt() != null ? ext.getRequestedAt().toLocalDate().format(formatter) : null))
                    .newDueDate(ext.getRequestedDueDate() != null ? ext.getRequestedDueDate().format(formatter) : null)
                    .build());
        }

        String customerName = order.getCustomer() != null && order.getCustomer().getFullName() != null ? order.getCustomer().getFullName() : "Chưa cập nhật";
        String rawPhone = order.getCustomer() != null ? order.getCustomer().getPhone() : null;
        String customerPhone = (rawPhone != null && rawPhone.length() >= 3) ? "*******" + rawPhone.substring(rawPhone.length() - 3) : "***";

        long extensionCount = borrowExtensionRepository.countByBorrowOrderIdAndStatus(order.getId(), BorrowExtensionStatus.APPROVED);

        int overdueDays = 0;
        if (order.getDueDate() != null) {
            LocalDate compareDate = order.getActualReturnDate() != null ? order.getActualReturnDate() : LocalDate.now();
            if (compareDate.isAfter(order.getDueDate())) {
                overdueDays = (int) java.time.temporal.ChronoUnit.DAYS.between(order.getDueDate(), compareDate);
            }
        }

        return BorrowOrderDetailResponseDto.builder()
                .id(order.getOrderCode())
                .borrowDate(borrowDateStr)
                .dueDate(dueDateStr)
                .actualReturnDate(actualReturnDateStr)
                .deadlineDate(dueDateStr) // Same as dueDate
                .reminderDate(reminderDateStr)
                .borrowSuccessDate(borrowDateStr)
                .status(order.getStatus().name().toLowerCase())
                .customerName(customerName)
                .customerPhone(customerPhone)
                .deposit(actualDepositHeld != null ? currencyFormatter.format(actualDepositHeld) : "0 đ")
                .rentalFee(rentalFeeFormatted)
                .lateFee(lateFeeFormatted)
                .paidOnline(currencyFormatter.format(totalPaidOnline))
                .total(currencyFormatter.format(totalToDisplay))
                .settlementAmount(currencyFormatter.format(settlementAmount))
                .settlementType(settlementType)
                .books(bookItems)
                .extensionCount((int) extensionCount)
                .overdueDays(overdueDays)
                .orderDate(order.getCreatedAt() != null ? order.getCreatedAt().toLocalDate().format(formatter) : null)
                .pickupDate(order.getPickupDate() != null ? order.getPickupDate().format(formatter) : null)
                .pickedUpDate(order.getBorrowDate() != null ? order.getBorrowDate().format(formatter) : null)
                .dueDateIso(order.getDueDate() != null ? order.getDueDate().toString() : null)
                .extensions(extensions)
                .maxExtensions(feeCalculatorService.getActivePolicy().getMaxExtensions() != null
                        ? feeCalculatorService.getActivePolicy().getMaxExtensions() : 2)
                .returnFine(order.getStatus() == BorrowOrderStatus.CANCELLED ? "0 đ" : currencyFormatter.format(returnFines))
                .build();
    }

    // ----- To BorrowHistoryResponseDto -----
    public library.dto.borrow.BorrowHistoryResponseDto toBorrowHistoryResponseDto(BorrowOrderEntity order) {
        if (order == null) return null;

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd 'Tháng' MM, yyyy");
        java.text.NumberFormat currencyFormatter = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.of("vi", "VN"));

        String title = "Chưa cập nhật";
        String author = "Chưa cập nhật tác giả";
        String imgSrc = null;

        if (order.getOrderDetails() != null && !order.getOrderDetails().isEmpty()) {
            BookEntity book = getBookFromDetail(order.getOrderDetails().get(0));
            title = getBookTitle(book);
            author = getAuthorName(book);
            imgSrc = book != null ? fileStorageService.resolveFullUrl(book.getImageUrl()) : null;
        }

        String depositFormatted = order.getTotalDeposit() != null ? currencyFormatter.format(order.getTotalDeposit()) : "0 đ";
        String depositReturnFormatted = depositFormatted;
        String status = order.getStatus().name().toLowerCase();

        BigDecimal storedLateFee = order.getTotalFee() != null && order.getSubtotalFee() != null
                ? order.getTotalFee().subtract(order.getSubtotalFee()) : BigDecimal.ZERO;
        if (storedLateFee.compareTo(BigDecimal.ZERO) < 0) storedLateFee = BigDecimal.ZERO;

        BigDecimal dynamicLateFee = calculatePendingLateFee(order);
        
        BigDecimal totalLateFee = storedLateFee.add(dynamicLateFee);
        String lateFeeFormatted = totalLateFee.compareTo(BigDecimal.ZERO) > 0 ? "+" + currencyFormatter.format(totalLateFee) : "0 đ";

        String borrowDateStr = order.getBorrowDate() != null ? order.getBorrowDate().format(formatter)
                : (order.getCreatedAt() != null ? order.getCreatedAt().toLocalDate().format(formatter) : "");
        String dueDateStr = order.getDueDate() != null ? order.getDueDate().format(formatter) : "";
        String actualReturnDateStr = order.getActualReturnDate() != null ? order.getActualReturnDate().format(formatter) : null;

        long extensionCount = borrowExtensionRepository.countByBorrowOrderIdAndStatus(order.getId(), BorrowExtensionStatus.APPROVED);

        java.util.List<String> bookTitles = new java.util.ArrayList<>();
        java.util.List<String> coverImages = new java.util.ArrayList<>();
        if (order.getOrderDetails() != null) {
            for (var detail : order.getOrderDetails()) {
                BookEntity detailBook = getBookFromDetail(detail);
                bookTitles.add(getBookTitle(detailBook));
                if (coverImages.size() < 3 && detailBook != null && detailBook.getImageUrl() != null) {
                    coverImages.add(fileStorageService.resolveFullUrl(detailBook.getImageUrl()));
                }
            }
        }
        String orderDateStr = order.getCreatedAt() != null ? order.getCreatedAt().toLocalDate().format(formatter) : borrowDateStr;
        String pickupDateStr = order.getPickupDate() != null ? order.getPickupDate().format(formatter) : null;

        return library.dto.borrow.BorrowHistoryResponseDto.builder()
                .orderDate(orderDateStr)
                .pickupDate(pickupDateStr)
                .bookCount(bookTitles.size())
                .bookTitles(bookTitles)
                .coverImages(coverImages)
                .lateFeeAmount(totalLateFee)
                .id(order.getOrderCode())
                .title(title)
                .author(author)
                .borrowDate(borrowDateStr)
                .dueDate(dueDateStr)
                .actualReturnDate(actualReturnDateStr)
                .deposit(depositFormatted)
                .depositReturn(depositReturnFormatted)
                .lateFee(lateFeeFormatted)
                .status(status)
                .extensionCount((int) extensionCount)
                .imgSrc(imgSrc)
                .build();
    }

    // ----- Helper Methods -----
    /**
     * Phí phạt trễ hạn tạm tính cho các cuốn chưa trả. Tính theo hạn trả chứ không theo trạng thái phiếu,
     * vì không có tác vụ nền nào tự chuyển phiếu BORROWED sang OVERDUE.
     */
    protected BigDecimal calculatePendingLateFee(BorrowOrderEntity order) {
        java.util.Set<BorrowOrderStatus> active = java.util.EnumSet.of(BorrowOrderStatus.BORROWED, BorrowOrderStatus.OVERDUE,
                BorrowOrderStatus.PENDING_RENEWAL, BorrowOrderStatus.PARTIALLY_RETURNED);
        if (!active.contains(order.getStatus()) || order.getDueDate() == null || !LocalDate.now().isAfter(order.getDueDate())) {
            return BigDecimal.ZERO;
        }
        long unreturnedBooksCount = order.getOrderDetails() != null ? order.getOrderDetails().stream()
                .filter(d -> d.getStatus() == BorrowOrderDetailStatus.BORROWING || d.getStatus() == BorrowOrderDetailStatus.OVERDUE)
                .count() : 0;
        return feeCalculatorService.calculateOverdueFee(order.getDueDate(), LocalDate.now()).multiply(new BigDecimal(unreturnedBooksCount));
    }

    protected String resolveOrderStatus(BorrowOrderEntity order) {
        if (order.getStatus() == BorrowOrderStatus.BORROWED && order.getDueDate() != null && LocalDate.now().isAfter(order.getDueDate())) {
            return "OVERDUE";
        }
        return order.getStatus().name();
    }

    protected String getAuthorName(BookEntity book) {
        if (book == null) {
            return "Chưa cập nhật tác giả";
        }
        if (book.getAuthors() != null && !book.getAuthors().isEmpty()) {
            return book.getAuthors().iterator().next().getName();
        } else if (book.getAuthor() != null && !book.getAuthor().isEmpty()) {
            return book.getAuthor();
        }
        return "Chưa cập nhật tác giả";
    }

    private BookEntity getBookFromDetail(BorrowOrderDetailEntity detail) {
        if (detail == null || detail.getBookCopy() == null) {
            return null;
        }
        return detail.getBookCopy().getBook();
    }

    private String getBookTitle(BookEntity book) {
        return book != null && book.getTitle() != null ? book.getTitle() : "Sách không còn tồn tại";
    }
}
