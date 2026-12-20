package library.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import library.common.base.BaseEntity;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "borrowing_policies")
@org.hibernate.annotations.Check(name = "chk_borrowing_policies_1", constraints = "max_books IS NULL OR max_books > 0")
@org.hibernate.annotations.Check(name = "chk_borrowing_policies_2", constraints = "max_borrow_days IS NULL OR max_borrow_days > 0")
@org.hibernate.annotations.Check(name = "chk_borrowing_policies_3", constraints = "max_extensions IS NULL OR max_extensions >= 0")
@org.hibernate.annotations.Check(name = "chk_borrowing_policies_4", constraints = "rental_fee_per_day IS NULL OR rental_fee_per_day >= 0")
@org.hibernate.annotations.Check(name = "chk_borrowing_policies_5", constraints = "overdue_fine_per_day IS NULL OR overdue_fine_per_day >= 0")
@org.hibernate.annotations.Check(name = "chk_borrowing_policies_6", constraints = "damage_fee_percent IS NULL OR damage_fee_percent BETWEEN 0 AND 100")
@org.hibernate.annotations.Check(name = "chk_borrowing_policies_7", constraints = "lost_book_multiplier IS NULL OR lost_book_multiplier >= 0")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowingPolicyEntity extends BaseEntity {

    @Column(name = "max_borrow_days")
    private Integer maxBorrowDays;

    @Column(name = "max_books")
    private Integer maxBooks;

    @Column(name = "rental_fee_per_day", precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal rentalFeePerDay = new BigDecimal("5000");

    @Column(name = "overdue_fine_per_day", precision = 10, scale = 2)
    private BigDecimal overdueFinePerDay;


    @Column(name = "damage_fee_percent", precision = 5, scale = 2)
    private BigDecimal damageFeePercent;

    @Column(name = "lost_book_multiplier", precision = 5, scale = 2)
    private BigDecimal lostBookMultiplier;

    @Column(name = "max_extensions")
    @Builder.Default
    private Integer maxExtensions = 2; // Default to 2 extensions allowed

}
