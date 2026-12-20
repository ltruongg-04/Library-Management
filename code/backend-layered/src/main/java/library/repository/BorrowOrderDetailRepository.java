package library.repository;

import library.entity.BorrowOrderDetailEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BorrowOrderDetailRepository extends JpaRepository<BorrowOrderDetailEntity, Integer> {
    List<BorrowOrderDetailEntity> findByBorrowOrderId(Integer borrowOrderId);
    java.util.Optional<BorrowOrderDetailEntity> findFirstByBookCopyIdAndStatusOrderByIdDesc(
            Integer bookCopyId, library.entity.BorrowOrderDetailStatus status);
    List<BorrowOrderDetailEntity> findByBorrowOrder(library.entity.BorrowOrderEntity borrowOrder);

    boolean existsByBookCopyId(Integer bookCopyId);

    /**
     * QT-09: tổng số bản sao một độc giả đang giữ hoặc sắp nhận trên mọi phiếu còn hiệu lực
     * (Chờ duyệt, Chờ nhận sách, Đang mượn, Chờ gia hạn, Trả một phần, Quá hạn).
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT COUNT(d) FROM BorrowOrderDetailEntity d
            WHERE d.borrowOrder.customer.id = :customerId
              AND d.status = library.entity.BorrowOrderDetailStatus.BORROWING
              AND d.borrowOrder.status IN (
                  library.entity.BorrowOrderStatus.PENDING,
                  library.entity.BorrowOrderStatus.READY,
                  library.entity.BorrowOrderStatus.BORROWED,
                  library.entity.BorrowOrderStatus.PENDING_RENEWAL,
                  library.entity.BorrowOrderStatus.PARTIALLY_RETURNED,
                  library.entity.BorrowOrderStatus.OVERDUE)
            """)
    long countActiveCopiesByCustomerId(@org.springframework.data.repository.query.Param("customerId") Integer customerId);
}
