package library.repository;

import library.entity.BookCopyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookCopyRepository extends JpaRepository<BookCopyEntity, Integer> {
    List<BookCopyEntity> findByBookId(Integer bookId);
    boolean existsByBarcode(String barcode);
    java.util.List<BookCopyEntity> findByBarcodeStartingWith(String prefix);
    java.util.Optional<BookCopyEntity> findByBarcode(String barcode);

    /**
     * Đọc bản sao theo mã QR và khóa bản ghi (SELECT ... FOR UPDATE) đến hết giao dịch,
     * để hai thủ thư không thể cùng cho mượn một bản sao.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT bc FROM BookCopyEntity bc WHERE bc.barcode = :barcode")
    java.util.Optional<BookCopyEntity> findByBarcodeForUpdate(@org.springframework.data.repository.query.Param("barcode") String barcode);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    BookCopyEntity findFirstByBookIdAndStatus(Integer bookId, library.entity.BookCopyStatus status);
    long countByStatus(library.entity.BookCopyStatus status);

    @org.springframework.data.jpa.repository.Query("SELECT bc.status, COUNT(bc) FROM BookCopyEntity bc GROUP BY bc.status")
    List<Object[]> countGroupedByStatus();
    boolean existsByBookIdAndStatusIn(Integer bookId, List<library.entity.BookCopyStatus> statuses);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("UPDATE BookCopyEntity bc SET bc.status = :status, bc.conditionNote = :note WHERE bc.book.id = :bookId")
    void updateStatusByBookId(@org.springframework.data.repository.query.Param("bookId") Integer bookId, 
                             @org.springframework.data.repository.query.Param("status") library.entity.BookCopyStatus status, 
                             @org.springframework.data.repository.query.Param("note") String note);
}
