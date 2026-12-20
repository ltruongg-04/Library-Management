package library.unitest;

import library.entity.CustomerEntity;
import library.entity.UserEntity;
import library.repository.CustomerRepository;
import library.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Year;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mã thẻ thư viện LIB-{năm cấp}-{mã độc giả} cần khóa chính của hồ sơ nên được sinh sau khi lưu.
 * Chạy trên H2 để kiểm tra mã thực sự được ghi xuống cơ sở dữ liệu khi giao dịch kết thúc.
 */
@DataJpaTest(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class LibraryCardPersistenceTest {

    @Autowired private CustomerRepository customerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanUp() {
        customerRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Độc giả có tài khoản được ghi mã thẻ LIB-{năm}-{mã độc giả 5 chữ số} ngay khi tạo hồ sơ; khách vãng lai không có thẻ")
    void cardNumberIsPersistedOnCreate() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Integer memberId = tx.execute(status -> {
            UserEntity user = userRepository.save(UserEntity.builder()
                    .fullName("Reader").email("reader@example.com").password("hash").build());
            return customerRepository.save(CustomerEntity.builder()
                    .fullName("Reader").phone("0901000001").user(user).build()).getId();
        });
        Integer guestId = tx.execute(status -> customerRepository.save(CustomerEntity.builder()
                .fullName("Guest").phone("0901000002").build()).getId());

        CustomerEntity member = customerRepository.findById(memberId).orElseThrow();
        assertThat(member.getLibraryCardNo())
                .isEqualTo(String.format("LIB-%d-%05d", Year.now().getValue(), memberId));
        assertThat(customerRepository.findById(guestId).orElseThrow().getLibraryCardNo()).isNull();
    }
}
