/**
 * Utility functions for parsing and validating barcodes and QR codes for books.
 */

/**
 * Trích xuất mã ISBN từ chuỗi quét được từ QR Code hoặc Barcode.
 * Hỗ trợ các trường hợp:
 * 1. Chuỗi JSON (ví dụ: {"isbn": "9786043658231", ...})
 * 2. Đường link URL (ví dụ: https://.../isbn/9786043658231 hoặc ...?isbn=978...)
 * 3. Chuỗi có tiền tố (ví dụ: "ISBN: 978-604-365-823-1")
 * 4. Chuỗi số mã vạch EAN-13 / ISBN-13 hoặc ISBN-10 thông thường
 */
export function extractIsbnFromScannedText(rawText: string): string {
    if (!rawText) return "";
    const text = rawText.trim();

    // 1. Kiểm tra nếu là chuỗi JSON
    if (text.startsWith("{") && text.endsWith("}")) {
        try {
            const parsed = JSON.parse(text);
            if (parsed.isbn) {
                return cleanIsbnString(String(parsed.isbn));
            }
            if (parsed.code) {
                return cleanIsbnString(String(parsed.code));
            }
        } catch {
            // Không phải JSON hợp lệ, tiếp tục xử lý bên dưới
        }
    }

    // 2. Tìm kiếm ISBN-13 bằng Regex (bắt đầu bằng 978 hoặc 979, có hoặc không có dấu gạch ngang)
    const isbn13Regex = /(?:ISBN(?:-13)?:?\s*)?(97[89][-\s]?[0-9]{1,5}[-\s]?[0-9]+[-\s]?[0-9]+[-\s]?[0-9])/i;
    const match13 = text.match(isbn13Regex);
    if (match13 && match13[1]) {
        return cleanIsbnString(match13[1]);
    }

    // 3. Tìm kiếm ISBN-10 bằng Regex (10 ký tự số hoặc kết thúc bằng X)
    const isbn10Regex = /(?:ISBN(?:-10)?:?\s*)?([0-9]{1,5}[-\s]?[0-9]+[-\s]?[0-9]+[-\s]?[0-9X])/i;
    const match10 = text.match(isbn10Regex);
    if (match10 && match10[1]) {
        const cleaned = cleanIsbnString(match10[1]);
        if (cleaned.length === 10) {
            return cleaned;
        }
    }

    // 4. Tìm trong URL params (ví dụ: ?isbn=... hoặc /book/...)
    if (text.includes("http://") || text.includes("https://")) {
        try {
            const url = new URL(text);
            const isbnParam = url.searchParams.get("isbn") || url.searchParams.get("q") || url.searchParams.get("barcode");
            if (isbnParam) {
                return cleanIsbnString(isbnParam);
            }
            // Thử trích xuất từ pathname
            const segments = url.pathname.split("/").filter(Boolean);
            for (const seg of segments) {
                const cleanedSeg = cleanIsbnString(seg);
                if (isValidIsbnLength(cleanedSeg)) {
                    return cleanedSeg;
                }
            }
        } catch {
            // URL parse fail
        }
    }

    // 5. Fallback: Lấy toàn bộ số / chữ cái X và kiểm tra độ dài
    const fallbackClean = cleanIsbnString(text);
    if (isValidIsbnLength(fallbackClean)) {
        return fallbackClean;
    }

    return text;
}

/**
 * Loại bỏ ký tự đặc biệt, dấu gạch ngang, khoảng trắng
 */
export function cleanIsbnString(isbn: string): string {
    return isbn.replace(/[^0-9X]/gi, "").toUpperCase();
}

/**
 * Kiểm tra độ dài cơ bản của ISBN (10 hoặc 13 số)
 */
export function isValidIsbnLength(isbn: string): boolean {
    const cleaned = cleanIsbnString(isbn);
    return cleaned.length === 10 || cleaned.length === 13;
}

/**
 * Chuẩn hóa nội dung đọc được từ nhãn QR của bản sao sách (cuốn sách vật lý).
 * Nội dung QR chỉ là mã định danh bản sao (ví dụ: B12-3F9A1C), nên chỉ cần bỏ
 * khoảng trắng và đưa về chữ hoa. Máy chủ cũng chuẩn hóa lại một lần nữa.
 */
export function normalizeCopyCode(rawText: string): string {
    return (rawText || "").replace(/\s+/g, "").toUpperCase();
}

/** Mã bản sao sách: B{mã đầu sách}-{6 ký tự chữ in hoa hoặc chữ số}, ví dụ B12-A3F9C1 (Bảng 3.34). */
export const COPY_CODE_PATTERN = /^B\d+-[A-Z0-9]{6}$/;

/** Mã thẻ thư viện: LIB-{năm cấp}-{mã độc giả}, ví dụ LIB-2026-00015 (Bảng 3.34). */
export const LIBRARY_CARD_PATTERN = /^LIB-\d{4}-\d{5,}$/;

export type ScannedCodeKind = "copy" | "card" | "invalid";

/**
 * Phân loại mã đã chuẩn hóa theo tiền tố và định dạng. Dùng để phản hồi ngay trên giao diện,
 * không gửi lên máy chủ những mã chắc chắn sai, và phát hiện quét nhầm thẻ vào ô quét sách.
 */
export function classifyScannedCode(code: string): ScannedCodeKind {
    if (COPY_CODE_PATTERN.test(code)) return "copy";
    if (LIBRARY_CARD_PATTERN.test(code)) return "card";
    return "invalid";
}

/**
 * Kiểm tra mã quét vào ô nhận mã cuốn sách. Trả về thông báo lỗi nếu mã không phải mã bản sao,
 * hoặc null nếu hợp lệ để gửi lên máy chủ.
 */
export function copyCodeError(code: string, messages: { invalid: string; cardInCopyField: string }): string | null {
    const kind = classifyScannedCode(code);
    if (kind === "copy") return null;
    return (kind === "card" ? messages.cardInCopyField : messages.invalid) + code;
}
