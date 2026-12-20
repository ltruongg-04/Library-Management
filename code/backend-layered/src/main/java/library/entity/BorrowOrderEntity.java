package library.entity;

import jakarta.persistence.*;
import library.common.base.BaseEntity;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "borrow_orders",
    indexes = {
        @Index(name = "idx_borrow_orders_status_created", columnList = "status,created_at"),
        @Index(name = "idx_borrow_orders_customer_status", columnList = "customer_id,status")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_borrow_orders_order_code", columnNames = {"order_code"})
    })
@org.hibernate.annotations.Check(name = "chk_borrow_orders_1", constraints = "total_deposit IS NULL OR total_deposit >= 0")
@org.hibernate.annotations.Check(name = "chk_borrow_orders_2", constraints = "total_fee IS NULL OR total_fee >= 0")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowOrderEntity extends BaseEntity {

    @Column(name = "order_code", length = 50)
    private String orderCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private CustomerEntity customer;

    @Column(name = "borrow_date")
    private LocalDate borrowDate;

    @Column(name = "pickup_date")
    private LocalDate pickupDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "actual_return_date")
    private LocalDate actualReturnDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    @org.hibernate.annotations.ColumnDefault("'PENDING'")
    private BorrowOrderStatus status = BorrowOrderStatus.PENDING;

    @Column(name = "subtotal_fee", precision = 10, scale = 2)
    private BigDecimal subtotalFee;

    @Column(name = "discount_percent", precision = 5, scale = 2)
    private BigDecimal discountPercent;

    @Column(name = "discount_amount", precision = 10, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "total_fee", precision = 10, scale = 2)
    private BigDecimal totalFee;

    @Column(name = "total_deposit", precision = 10, scale = 2)
    private BigDecimal totalDeposit;

    @OneToMany(mappedBy = "borrowOrder", fetch = FetchType.LAZY)
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    private List<BorrowOrderDetailEntity> orderDetails = new ArrayList<>();

    // Business Logic Methods
    public void addExtensionFee(BigDecimal fee) {
        BigDecimal currentSubtotal = this.subtotalFee != null ? this.subtotalFee : BigDecimal.ZERO;
        BigDecimal currentTotal = this.totalFee != null ? this.totalFee : BigDecimal.ZERO;
        this.subtotalFee = currentSubtotal.add(fee);
        this.totalFee = currentTotal.add(fee);
    }

    public void approveExtension(LocalDate newDueDate) {
        this.dueDate = newDueDate;
        this.status = BorrowOrderStatus.BORROWED;
    }

    public void rejectExtensionRevertStatus() {
        if (this.dueDate != null && this.dueDate.isBefore(LocalDate.now())) {
            this.status = BorrowOrderStatus.OVERDUE;
        } else {
            this.status = BorrowOrderStatus.BORROWED;
        }
    }

    // ===== Chuyển trạng thái phiếu mượn theo Hình 2.1 =====

    /** Duyệt phiếu: Chờ duyệt → Chờ nhận sách. */
    public void approve() {
        requireStatus("Chỉ phiếu chờ duyệt mới có thể duyệt", BorrowOrderStatus.PENDING);
        status = BorrowOrderStatus.READY;
    }

    /** Thủ thư từ chối: Chờ duyệt, Chờ nhận sách → Bị từ chối. */
    public void reject() {
        requireStatus("Chỉ phiếu chờ duyệt hoặc chờ lấy mới có thể từ chối", BorrowOrderStatus.PENDING, BorrowOrderStatus.READY);
        status = BorrowOrderStatus.REJECTED;
    }

    /** Độc giả hủy, chưa đóng cọc, quá hạn chờ duyệt hoặc không đến nhận sách: Chờ duyệt, Chờ nhận sách → Đã hủy. */
    public void cancel() {
        requireStatus("Chỉ có thể hủy phiếu đang chờ duyệt hoặc chờ lấy sách", BorrowOrderStatus.PENDING, BorrowOrderStatus.READY);
        status = BorrowOrderStatus.CANCELLED;
    }

    /** Quét QR, giao sách: Chờ nhận sách → Đang mượn. */
    public void confirmPickup() {
        requireStatus("Chỉ phiếu chờ lấy sách mới có thể xác nhận giao sách", BorrowOrderStatus.READY);
        status = BorrowOrderStatus.BORROWED;
        borrowDate = LocalDate.now();
    }

    public boolean canRequestExtension() {
        return status == BorrowOrderStatus.BORROWED || status == BorrowOrderStatus.OVERDUE;
    }

    /** Yêu cầu gia hạn: Đang mượn, Quá hạn → Chờ gia hạn. */
    public void requestExtension() {
        requireStatus("Chỉ phiếu đang mượn hoặc quá hạn mới có thể gia hạn", BorrowOrderStatus.BORROWED, BorrowOrderStatus.OVERDUE);
        status = BorrowOrderStatus.PENDING_RENEWAL;
    }

    /**
     * Cập nhật tiến độ trả sau khi các dòng chi tiết đã được nhận trả:
     * mọi cuốn đã trả, hư hỏng hoặc mất → Đã trả; còn cuốn đang mượn → Trả một phần.
     */
    public void updateReturnProgress() {
        boolean allReturned = orderDetails.stream().noneMatch(BorrowOrderDetailEntity::isOutstanding);
        if (allReturned) {
            status = BorrowOrderStatus.RETURNED;
            actualReturnDate = LocalDate.now();
        } else {
            status = BorrowOrderStatus.PARTIALLY_RETURNED;
        }
    }

    private void requireStatus(String message, BorrowOrderStatus... allowed) {
        for (BorrowOrderStatus s : allowed) {
            if (status == s) {
                return;
            }
        }
        throw new library.common.exception.CustomBusinessException(message);
    }
}
