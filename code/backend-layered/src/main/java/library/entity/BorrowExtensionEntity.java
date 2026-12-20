package library.entity;

import jakarta.persistence.*;
import library.common.base.BaseEntity;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "borrow_extensions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowExtensionEntity extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "borrow_order_id", nullable = false)
    private BorrowOrderEntity borrowOrder;

    @Column(name = "requested_due_date")
    private LocalDate requestedDueDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private AssistantEntity approvedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    @Builder.Default
    private BorrowExtensionStatus status = BorrowExtensionStatus.PENDING;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @Column(name = "requested_at")
    private LocalDateTime requestedAt;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    // ===== Xử lý yêu cầu gia hạn =====

    public void approve() {
        requirePending();
        status = BorrowExtensionStatus.APPROVED;
        approvedAt = LocalDateTime.now();
    }

    public void reject(String reason) {
        requirePending();
        status = BorrowExtensionStatus.REJECTED;
        approvedAt = LocalDateTime.now();
        if (reason != null) {
            note = reason;
        }
    }

    private void requirePending() {
        if (status != BorrowExtensionStatus.PENDING) {
            throw new library.common.exception.CustomBusinessException("Yêu cầu gia hạn đã được xử lý");
        }
    }
}
