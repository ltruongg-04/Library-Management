package library.common.utils;

import java.math.BigInteger;
import java.util.Collection;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Sinh và chuẩn hóa mã định danh bản sao sách, là nội dung được mã hóa trong QR dán trên sách.
 * Cấu trúc theo Bảng 3.34: B{mã đầu sách}-{6 ký tự}, ví dụ B12-A3F9C1. Sáu ký tự được lấy từ một
 * UUID ngẫu nhiên biểu diễn trên bảng 36 ký tự (chữ in hoa và chữ số).
 */
public final class CopyCodeUtil {

    private static final int RANDOM_LENGTH = 6;
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private CopyCodeUtil() {
    }

    /** Bỏ mọi khoảng trắng và đưa về chữ in hoa trước khi tra cứu. */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return WHITESPACE.matcher(raw).replaceAll("").toUpperCase(Locale.ROOT);
    }

    /**
     * Sinh mã chưa tồn tại: chưa có trong cơ sở dữ liệu và chưa được cấp trong cùng lượt tạo.
     * Mã vừa sinh được thêm vào {@code issuedInBatch}.
     */
    public static String generateUnique(Integer bookId, Predicate<String> existsInDatabase, Collection<String> issuedInBatch) {
        String code;
        do {
            code = "B" + bookId + "-" + randomPart();
        } while (issuedInBatch.contains(code) || existsInDatabase.test(code));
        issuedInBatch.add(code);
        return code;
    }

    private static String randomPart() {
        String hex = UUID.randomUUID().toString().replace("-", "");
        String base36 = new BigInteger(hex, 16).toString(36).toUpperCase(Locale.ROOT);
        String padded = "0".repeat(RANDOM_LENGTH) + base36;
        return padded.substring(padded.length() - RANDOM_LENGTH);
    }
}
