package library.entity;

import jakarta.persistence.*;
import library.common.base.BaseEntity;
import lombok.*;

@Entity
@Table(name = "customers",
    indexes = {
        @Index(name = "idx_customers_phone", columnList = "phone")
    })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerEntity extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", referencedColumnName = "id", unique = true)
    private UserEntity user;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "phone", nullable = false, length = 15)
    private String phone;

    @Column(name = "email")
    private String email;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "identity_card", unique = true, length = 20)
    private String identityCard;

    @Column(name = "library_card_no", unique = true, length = 50)
    private String libraryCardNo;

    @Column(name = "membership_tier_id")
    private Integer membershipTierId;

    /** Cấu trúc mã thẻ thư viện theo Bảng 3.34: LIB-{năm cấp}-{mã độc giả 5 chữ số}. */
    public static final java.util.regex.Pattern LIBRARY_CARD_PATTERN = java.util.regex.Pattern.compile("^LIB-\\d{4}-\\d{5,}$");

    /**
     * Sinh mã thẻ thư viện dạng LIB-{năm cấp}-{mã độc giả}, ví dụ LIB-2026-00015.
     * Mã này là nội dung của QR in trên thẻ thư viện, dùng để nhận diện độc giả tại quầy.
     */
    public static String generateLibraryCardNo(Integer customerId, int issueYear) {
        return String.format("LIB-%d-%05d", issueYear, customerId);
    }

    /**
     * Độc giả có tài khoản được cấp mã thẻ thư viện ngay khi hồ sơ được lưu. Khách vãng lai không có thẻ.
     * Mã cần mã độc giả nên chỉ được sinh sau khi bản ghi đã có khóa chính.
     */
    @PostPersist
    @PreUpdate
    public void assignLibraryCardNoIfMissing() {
        if (user != null && getId() != null && (libraryCardNo == null || libraryCardNo.isBlank())) {
            libraryCardNo = generateLibraryCardNo(getId(), java.time.Year.now().getValue());
        }
    }

    /** Khách vãng lai được tạo tại quầy, không có tài khoản đăng nhập. */
    public boolean isGuest() {
        return user == null;
    }
}
