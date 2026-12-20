package library.dto.borrow;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BorrowOrderDetailResponseDto {
    private String id; // Borrow order code
    private String borrowDate;
    private String dueDate;
    private String actualReturnDate;
    private String deadlineDate;
    private String reminderDate;
    private String borrowSuccessDate;
    private String deposit;
    private String rentalFee;
    private String lateFee;
    private String total;
    private String paidOnline;
    private String settlementAmount;
    private String settlementType;
    private String customerName;
    private String customerPhone;
    private String status;
    private Integer overdueDays;
    private Integer extensionCount;
    private List<BookItemDto> books;
    // Các mốc thời gian cho dòng tiến trình ở trang chi tiết
    private String orderDate;      // Ngày tạo phiếu
    private String pickupDate;     // Ngày hẹn nhận sách
    private String pickedUpDate;   // Ngày nhận sách thực tế (null nếu chưa nhận)
    private String dueDateIso;     // yyyy-MM-dd, để front-end tính số ngày còn lại
    private List<ExtensionItemDto> extensions;
    private Integer maxExtensions;  // Số lần gia hạn tối đa theo chính sách hiện hành
    private String returnFine;      // Tổng phạt đã ghi nhận khi trả sách (trễ hạn + hư hỏng/mất)

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExtensionItemDto {
        private String approvedDate;
        private String newDueDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BookItemDto {
        private String title;
        private String author;
        private String status;
        private String imgSrc;
        private Integer bookId;
        private String barcode;
    }
}
