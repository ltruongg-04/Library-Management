package library.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "borrow_order_details",
    indexes = {
        @Index(name = "idx_bod_copy_status", columnList = "book_copy_id,status")
    })
@org.hibernate.annotations.Check(name = "chk_borrow_order_details_1", constraints = "rental_fee IS NULL OR rental_fee >= 0")
@org.hibernate.annotations.Check(name = "chk_borrow_order_details_2", constraints = "deposit_price IS NULL OR deposit_price >= 0")
@org.hibernate.annotations.Check(name = "chk_borrow_order_details_3", constraints = "extension_fee IS NULL OR extension_fee >= 0")
@org.hibernate.annotations.Check(name = "chk_borrow_order_details_4", constraints = "carried_late_fee IS NULL OR carried_late_fee >= 0")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowOrderDetailEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "borrow_order_id", nullable = false)
    private BorrowOrderEntity borrowOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "book_copy_id", nullable = false)
    private BookCopyEntity bookCopy;

    @Column(name = "rental_fee", precision = 10, scale = 2)
    private BigDecimal rentalFee;

    @Column(name = "deposit_price", precision = 10, scale = 2)
    private BigDecimal depositPrice;

    /** Phí thuê cho những ngày được gia hạn của cuốn này (QT-17, QT-18); thu cùng phí thuê khi trả. */
    @Column(name = "extension_fee", precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal extensionFee = BigDecimal.ZERO;

    /**
     * Phí phạt những ngày đã trễ trước khi gia hạn (QT-18), tính theo cuốn (QT-22).
     * Được đưa vào phí phạt của lượt trả khi cuốn này được trả.
     */
    @Column(name = "carried_late_fee", precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal carriedLateFee = BigDecimal.ZERO;

    public BigDecimal extensionFeeOrZero() {
        return extensionFee != null ? extensionFee : BigDecimal.ZERO;
    }

    public BigDecimal carriedLateFeeOrZero() {
        return carriedLateFee != null ? carriedLateFee : BigDecimal.ZERO;
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private BorrowOrderDetailStatus status = BorrowOrderDetailStatus.BORROWING;

    // ===== Trạng thái từng cuốn trong phiếu =====

    public boolean isBorrowing() {
        return status == BorrowOrderDetailStatus.BORROWING;
    }

    /** Cuốn chưa được nhận trả (đang mượn hoặc quá hạn). */
    public boolean isOutstanding() {
        return status != BorrowOrderDetailStatus.RETURNED && status != BorrowOrderDetailStatus.LOST
                && status != BorrowOrderDetailStatus.DAMAGED && status != BorrowOrderDetailStatus.CANCELLED;
    }

    /** Nhận trả cuốn sách theo tình trạng: bình thường → Đã trả, hư hỏng → Hư hỏng, mất → Mất. */
    public void markReturned(ConditionStatus condition) {
        if (!isBorrowing()) {
            throw new library.common.exception.CustomBusinessException("Cuốn sách này không còn ở trạng thái đang mượn");
        }
        if (condition == ConditionStatus.DAMAGED) {
            status = BorrowOrderDetailStatus.DAMAGED;
        } else if (condition == ConditionStatus.LOST) {
            status = BorrowOrderDetailStatus.LOST;
        } else {
            status = BorrowOrderDetailStatus.RETURNED;
        }
    }

    /** Phiếu bị hủy hoặc từ chối: dòng chi tiết chuyển sang Đã hủy. */
    public void cancel() {
        status = BorrowOrderDetailStatus.CANCELLED;
    }
}
