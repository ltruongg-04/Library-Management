package library.entity;

import jakarta.persistence.*;
import library.common.base.BaseEntity;
import lombok.*;
import java.math.BigDecimal;

@Entity
@Table(name = "stock_receipt_details")
@org.hibernate.annotations.Check(name = "chk_stock_receipt_details_1", constraints = "quantity > 0")
@org.hibernate.annotations.Check(name = "chk_stock_receipt_details_2", constraints = "unit_price IS NULL OR unit_price >= 0")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StockReceiptDetailEntity extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receipt_id", nullable = false)
    private StockReceiptEntity stockReceipt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "book_id", nullable = false)
    private BookEntity book;

    @Column(nullable = false)
    private Integer quantity;

    @Column(name = "unit_price", precision = 15, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "total_price", precision = 15, scale = 2)
    private BigDecimal totalPrice;
}
