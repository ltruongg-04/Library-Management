// Trạng thái bản sao theo Bảng 2.9: Sẵn sàng, Tạm giữ, Đang mượn, Giữ chỗ, Hư hỏng, Mất
export type BookCopyStatus = "AVAILABLE" | "ON_HOLD" | "BORROWED" | "RESERVED" | "DAMAGED" | "LOST";

// Thủ thư chỉ được đổi thủ công giữa các trạng thái này; các trạng thái còn lại do nghiệp vụ mượn/trả/đặt giữ quyết định
export const MANUAL_BOOK_COPY_STATUSES: BookCopyStatus[] = ["AVAILABLE", "DAMAGED", "LOST"];

export interface BookCopy {
    id: number;
    bookId: number;
    bookTitle?: string;
    barcode: string;
    status: BookCopyStatus;
    conditionNote?: string;
}

export interface BookCopyUpdateRequest {
    status: BookCopyStatus;
    conditionNote?: string;
}
