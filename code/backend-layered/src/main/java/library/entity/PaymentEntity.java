package library.entity;

import jakarta.persistence.*;
import library.common.base.BaseEntity;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payments",
    indexes = {
        @Index(name = "idx_payments_transaction_code", columnList = "transaction_code"),
        @Index(name = "idx_payments_status_created", columnList = "payment_status,created_at")
    })
@org.hibernate.annotations.Check(name = "chk_payments_1", constraints = "amount IS NULL OR amount >= 0")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentEntity extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "borrow_order_id")
    private BorrowOrderEntity borrowOrder;

    @Column(name = "fine_id")
    private Integer fineId;

    @Column(name = "book_return_id")
    private Integer bookReturnId;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 30)
    private PaymentMethod paymentMethod;

    @Column(name = "transaction_code", length = 255)
    private String transactionCode;

    @Column(name = "amount", precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", length = 30)
    private PaymentType paymentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", length = 30)
    @org.hibernate.annotations.ColumnDefault("'PENDING'")
    private PaymentStatus paymentStatus;

    @Column(name = "processed_by")
    private Integer processedBy;

    @Column(name = "payment_date")
    private LocalDateTime paymentDate;

    // ===== Trạng thái giao dịch =====

    public boolean isPending() {
        return paymentStatus == PaymentStatus.PENDING;
    }

    /** Xác nhận đã thu tiền (tiền mặt, hoặc IPN VNPay báo thành công): Chờ → Thành công. */
    public void markSuccess() {
        requirePending();
        paymentStatus = PaymentStatus.SUCCESS;
        paymentDate = LocalDateTime.now();
    }

    /** VNPay báo thất bại, hoặc phiếu bị hủy khi chưa thu tiền: Chờ → Thất bại. */
    public void markFailed() {
        requirePending();
        paymentStatus = PaymentStatus.FAILED;
        paymentDate = LocalDateTime.now();
    }

    /** Hoàn tiền cho giao dịch đã thu: Thành công → Đã hoàn tiền. */
    public void markRefunded(Integer processedByUserId) {
        if (paymentStatus != PaymentStatus.SUCCESS) {
            throw new library.common.exception.CustomBusinessException("Chỉ có thể hoàn tiền các giao dịch đã thanh toán");
        }
        paymentStatus = PaymentStatus.REFUNDED;
        processedBy = processedByUserId;
    }

    private void requirePending() {
        if (!isPending()) {
            throw new library.common.exception.CustomBusinessException("Giao dịch " + transactionCode + " đã được xử lý");
        }
    }
}
