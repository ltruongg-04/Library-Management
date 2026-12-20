package library.entity;

import jakarta.persistence.*;
import library.common.base.BaseEntity;
import lombok.*;

@Entity
@Table(name = "book_copies",
    indexes = {
        @Index(name = "idx_book_copies_book_status", columnList = "book_id,status")
    })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@org.hibernate.annotations.BatchSize(size = 50)
public class BookCopyEntity extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "book_id", nullable = false)
    @org.hibernate.annotations.NotFound(action = org.hibernate.annotations.NotFoundAction.IGNORE)
    private BookEntity book;

    @Column(name = "barcode", unique = true, nullable = false, length = 50)
    private String barcode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    @org.hibernate.annotations.ColumnDefault("'AVAILABLE'")
    private BookCopyStatus status = BookCopyStatus.AVAILABLE;

    @Column(name = "condition_note", columnDefinition = "TEXT")
    private String conditionNote;

    // ===== Chuyển trạng thái bản sao theo biểu đồ State Machine bản sao sách (Chương 2) =====

    public boolean isAvailable() {
        return status == BookCopyStatus.AVAILABLE;
    }

    /** Bản sao còn lưu thông được (không hư hỏng, không mất). */
    public boolean isInCirculation() {
        return status != BookCopyStatus.DAMAGED && status != BookCopyStatus.LOST;
    }

    /** Đặt mượn trực tuyến: Sẵn sàng hoặc Giữ chỗ (của chính người đặt) → Tạm giữ. */
    public void hold() {
        requireStatus("tạm giữ", BookCopyStatus.AVAILABLE, BookCopyStatus.RESERVED);
        status = BookCopyStatus.ON_HOLD;
    }

    /** Mượn tại quầy hoặc giao sách: Sẵn sàng, Giữ chỗ, Tạm giữ → Đang mượn. */
    public void markBorrowed() {
        requireStatus("cho mượn", BookCopyStatus.AVAILABLE, BookCopyStatus.RESERVED, BookCopyStatus.ON_HOLD);
        status = BookCopyStatus.BORROWED;
    }

    /** Trả sách khi có người đặt giữ, hoặc chuyển chỗ giữ cho người kế tiếp: → Giữ chỗ. */
    public void markReserved() {
        requireStatus("giữ chỗ", BookCopyStatus.BORROWED, BookCopyStatus.RESERVED);
        status = BookCopyStatus.RESERVED;
    }

    /** Trả sách bình thường, hủy hoặc từ chối phiếu, hết hạn giữ chỗ: → Sẵn sàng. Bản sao đã ngừng lưu thông giữ nguyên. */
    public void release() {
        if (isInCirculation()) {
            status = BookCopyStatus.AVAILABLE;
        }
    }

    /** Nhận trả theo tình trạng: hư hỏng → Hư hỏng, mất → Mất. Trả bình thường do release() hoặc markReserved() xử lý. */
    public void markReturnedAs(ConditionStatus condition) {
        requireStatus("nhận trả", BookCopyStatus.BORROWED);
        if (condition == ConditionStatus.DAMAGED) {
            status = BookCopyStatus.DAMAGED;
        } else if (condition == ConditionStatus.LOST) {
            status = BookCopyStatus.LOST;
        }
    }

    /**
     * Thủ thư đổi thủ công giữa Sẵn sàng, Hư hỏng và Mất (sửa xong, kiểm kho, tìm lại sách).
     * Đang mượn, Tạm giữ và Giữ chỗ chỉ thay đổi qua nghiệp vụ mượn, trả, đặt giữ.
     */
    public void changeStatusManually(BookCopyStatus newStatus) {
        java.util.Set<BookCopyStatus> manual = java.util.EnumSet.of(BookCopyStatus.AVAILABLE, BookCopyStatus.DAMAGED, BookCopyStatus.LOST);
        if (!manual.contains(status) || !manual.contains(newStatus)) {
            throw new library.common.exception.CustomBusinessException(
                    "Không thể đổi trạng thái bản sao từ " + status + " sang " + newStatus
                            + ". Trạng thái Đang mượn, Tạm giữ và Giữ chỗ chỉ thay đổi qua nghiệp vụ mượn, trả, đặt giữ.");
        }
        status = newStatus;
    }

    private void requireStatus(String action, BookCopyStatus... allowed) {
        for (BookCopyStatus s : allowed) {
            if (status == s) {
                return;
            }
        }
        throw new library.common.exception.CustomBusinessException("Bản sao " + barcode + " đang ở trạng thái " + status + ", không thể " + action);
    }
}
