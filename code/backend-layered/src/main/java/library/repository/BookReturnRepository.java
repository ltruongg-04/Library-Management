package library.repository;

import library.entity.BookReturnEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BookReturnRepository extends JpaRepository<BookReturnEntity, Integer> {
    java.util.List<BookReturnEntity> findByBorrowOrderId(Integer borrowOrderId);

    /**
     * Doanh thu theo tháng (CN-QT03) = phí thuê + phí phạt, bồi thường của các cuốn được trả, ghi nhận theo tháng trả.
     * Chỉ tính cuốn đã hoàn tất trả (chi tiết phiếu ở Đã trả, Hư hỏng hoặc Mất); lượt trả còn chờ thanh toán chưa được tính.
     * Tiền cọc không phải doanh thu vì được hoàn lại hoặc khấu trừ vào các khoản trên.
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT FUNCTION('YEAR', r.returnDate), FUNCTION('MONTH', r.returnDate),
                   SUM(COALESCE(od.rentalFee, 0) + COALESCE(od.extensionFee, 0) + COALESCE(rd.fineAmount, 0))
            FROM BookReturnDetailEntity rd
            JOIN rd.bookReturn r
            JOIN BorrowOrderDetailEntity od ON od.borrowOrder = r.borrowOrder AND od.bookCopy = rd.bookCopy
            WHERE r.returnDate IS NOT NULL
              AND od.status IN (library.entity.BorrowOrderDetailStatus.RETURNED,
                                library.entity.BorrowOrderDetailStatus.DAMAGED,
                                library.entity.BorrowOrderDetailStatus.LOST)
            GROUP BY FUNCTION('YEAR', r.returnDate), FUNCTION('MONTH', r.returnDate)
            ORDER BY FUNCTION('YEAR', r.returnDate), FUNCTION('MONTH', r.returnDate)
            """)
    java.util.List<Object[]> findMonthlyRevenue();
}
