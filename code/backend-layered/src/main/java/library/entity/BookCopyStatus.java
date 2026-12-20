package library.entity;

/**
 * Trạng thái của một bản sao sách, theo Bảng 2.9 của báo cáo.
 */
public enum BookCopyStatus {
    AVAILABLE,    // Sẵn sàng: có trên kệ, cho mượn được
    ON_HOLD,      // Tạm giữ: đã gắn với một phiếu online, chờ độc giả đến nhận
    BORROWED,     // Đang mượn: độc giả đang giữ sách
    RESERVED,     // Giữ chỗ: dành riêng cho người đứng đầu hàng đợi đặt giữ
    DAMAGED,      // Hư hỏng: tạm ngừng cho mượn để kiểm tra, sửa chữa
    LOST          // Mất: không còn trong kho
}
