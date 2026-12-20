package library.service.impl.helper;

import library.common.exception.CustomBusinessException;
import library.entity.BorrowingPolicyEntity;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;

/**
 * Kiểm tra các thông số chính sách mượn (Bảng 2.7) trước khi lưu, dùng chung cho mọi đường cập nhật chính sách.
 */
public final class BorrowingPolicyValidator {

    private BorrowingPolicyValidator() {
    }

    public static void validate(BorrowingPolicyEntity policy) {
        requireAtLeast(policy.getMaxBorrowDays(), 1, "Thời hạn mượn tối đa phải từ 1 ngày trở lên");
        requireAtLeast(policy.getMaxBooks(), 1, "Số sách mượn tối đa phải từ 1 cuốn trở lên");
        requireAtLeast(policy.getMaxExtensions(), 0, "Số lần gia hạn tối đa không được âm");
        requireNonNegative(policy.getRentalFeePerDay(), "Phí thuê không được âm");
        requireNonNegative(policy.getOverdueFinePerDay(), "Phí phạt quá hạn không được âm");
        requireNonNegative(policy.getDamageFeePercent(), "Tỷ lệ phí hư hỏng không được âm");
        requireNonNegative(policy.getLostBookMultiplier(), "Hệ số phí làm mất sách không được âm");
    }

    private static void requireAtLeast(Integer value, int min, String message) {
        if (value != null && value < min) {
            throw new CustomBusinessException(message, HttpStatus.BAD_REQUEST);
        }
    }

    private static void requireNonNegative(BigDecimal value, String message) {
        if (value != null && value.signum() < 0) {
            throw new CustomBusinessException(message, HttpStatus.BAD_REQUEST);
        }
    }
}
