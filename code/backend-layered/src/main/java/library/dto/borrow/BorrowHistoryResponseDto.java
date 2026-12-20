package library.dto.borrow;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BorrowHistoryResponseDto {
    private String id;
    private String title;
    private String author;
    private String borrowDate;
    private String dueDate;
    private String actualReturnDate;
    private String deposit;
    private String depositReturn;
    private String lateFee;
    private String status;
    private Integer extensionCount;
    private String imgSrc;

    /** Ngày tạo phiếu (dd/MM/yyyy) */
    private String orderDate;
    /** Ngày hẹn nhận sách tại quầy (dd/MM/yyyy), dùng cho phiếu chờ duyệt / sẵn sàng */
    private String pickupDate;
    /** Số cuốn trong phiếu */
    private Integer bookCount;
    /** Tên các cuốn trong phiếu, theo thứ tự chi tiết phiếu */
    private java.util.List<String> bookTitles;
    /** Ảnh bìa của tối đa 3 cuốn đầu tiên */
    private java.util.List<String> coverImages;
    /** Phí phạt quá hạn (tạm tính) dạng số, để giao diện tự định dạng */
    private java.math.BigDecimal lateFeeAmount;
}
