package library.dto.admin;

import library.entity.BorrowOrderStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Kết quả tra cứu phiếu mượn đang hoạt động từ mã QR của bản sao sách (dùng cho trả sách bằng QR).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CopyBorrowLookupDto {
    private Integer borrowOrderId;
    private String orderCode;
    private BorrowOrderStatus orderStatus;
    private Integer bookCopyId;
    private String barcode;
    private String bookTitle;
    private String customerName;
    private LocalDate dueDate;
}
