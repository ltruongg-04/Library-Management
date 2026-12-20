package library.entity;

import jakarta.persistence.*;
import library.common.base.BaseEntity;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "reservations",
    indexes = {
        @Index(name = "idx_reservations_book_status_date", columnList = "book_id,status,reservation_date"),
        @Index(name = "idx_reservations_status_notified", columnList = "status,notified_at")
    })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@org.hibernate.annotations.SQLDelete(sql = "UPDATE reservations SET is_deleted = true WHERE id=?")
@org.hibernate.annotations.SQLRestriction("is_deleted = false")
public class ReservationEntity extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private CustomerEntity customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "book_id", nullable = false)
    private BookEntity book;

    @Column(name = "reservation_date", nullable = false)
    private LocalDateTime reservationDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @org.hibernate.annotations.ColumnDefault("'PENDING'")
    private ReservationStatus status;

    @Column(name = "is_deleted", nullable = false)
    @Builder.Default
    @org.hibernate.annotations.ColumnDefault("0")
    private boolean isDeleted = false;

    @Column(name = "notified_at")
    private LocalDateTime notifiedAt;

    // ===== Vòng đời lượt đặt giữ =====

    /** Có bản sao được giữ cho người đặt: Chờ → Đã thông báo. */
    public void notifyAvailable() {
        if (status != ReservationStatus.PENDING) {
            throw new library.common.exception.CustomBusinessException("Chỉ lượt đặt giữ đang chờ mới được thông báo");
        }
        status = ReservationStatus.NOTIFIED;
        notifiedAt = LocalDateTime.now();
    }

    /** Người đặt giữ đã nhận sách: Đã thông báo → Hoàn tất. */
    public void complete() {
        if (status != ReservationStatus.NOTIFIED) {
            throw new library.common.exception.CustomBusinessException("Chỉ lượt đặt giữ đã thông báo mới có thể hoàn tất");
        }
        status = ReservationStatus.COMPLETED;
    }

    public boolean isActive() {
        return status == ReservationStatus.PENDING || status == ReservationStatus.NOTIFIED;
    }

    /** Độc giả hủy, hoặc quá hạn đến nhận sách (QT-27): Chờ, Đã thông báo → Đã hủy. */
    public void cancel() {
        if (!isActive()) {
            throw new library.common.exception.CustomBusinessException("Lượt đặt giữ đã kết thúc");
        }
        status = ReservationStatus.CANCELLED;
    }
}
