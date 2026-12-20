/** Trạng thái hiển thị đã chuẩn hoá (không phân biệt hoa/thường như back-end trả về). */
export type LoanStatus = "pending" | "ready" | "borrowed" | "pending_renewal" | "partially_returned" | "overdue" | "returned" | "cancelled" | "rejected";

export type LoanTab = "all" | "waiting" | "borrowing" | "overdue" | "returned" | "cancelled";

export const DUE_SOON_DAYS = 3;

/** Nhận "dd/MM/yyyy" (định dạng back-end) hoặc "yyyy-MM-dd" (ISO), tính theo giờ địa phương. */
export function parseDate(value?: string | null): Date | null {
    if (!value) return null;
    const m = value.match(/^(\d{1,2})\/(\d{1,2})\/(\d{4})/);
    const iso = value.match(/^(\d{4})-(\d{2})-(\d{2})$/);
    const d = m ? new Date(Number(m[3]), Number(m[2]) - 1, Number(m[1])) : iso ? new Date(Number(iso[1]), Number(iso[2]) - 1, Number(iso[3])) : new Date(value);
    return Number.isNaN(d.getTime()) ? null : d;
}

/** Số ngày từ hôm nay đến ngày cho trước (âm nếu đã qua). */
export function daysFromToday(date: Date): number {
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const target = new Date(date);
    target.setHours(0, 0, 0, 0);
    return Math.round((target.getTime() - today.getTime()) / 86_400_000);
}

export function getLoanStatus(loan: { status?: string | null; dueDate?: string | null }): LoanStatus {
    const s = (loan.status || "").toLowerCase() as LoanStatus;
    // Phiếu "đang mượn" đã qua hạn trả nhưng hệ thống chưa kịp chuyển trạng thái
    if (s === "borrowed") {
        const due = parseDate(loan.dueDate);
        if (due && daysFromToday(due) < 0) return "overdue";
    }
    return s;
}

export function getLoanTab(status: LoanStatus): Exclude<LoanTab, "all"> {
    switch (status) {
        case "pending":
        case "ready":
            return "waiting";
        case "borrowed":
        case "pending_renewal":
        case "partially_returned":
            return "borrowing";
        case "overdue":
            return "overdue";
        case "returned":
            return "returned";
        default:
            return "cancelled";
    }
}

export function isActive(status: LoanStatus): boolean {
    return status !== "returned" && status !== "cancelled" && status !== "rejected";
}

/** Độc giả đang giữ sách (đã nhận tại quầy, chưa trả hết). */
export function isPickedUp(status: LoanStatus): boolean {
    return status === "borrowed" || status === "overdue" || status === "pending_renewal" || status === "partially_returned";
}

export function formatMoney(amount?: number | null): string {
    return `${Math.round(amount ?? 0).toLocaleString("vi-VN")} đ`;
}
