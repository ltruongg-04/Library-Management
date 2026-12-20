package library.config;

import library.entity.CustomerEntity;
import library.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cấp lại mã thẻ thư viện theo cấu trúc LIB-{năm cấp}-{mã độc giả} (Bảng 3.34) cho các độc giả có tài khoản
 * đang mang mã cũ (dạng LIB-XXXXXXXX) hoặc chưa có mã. Khách vãng lai không có thẻ nên không bị ảnh hưởng.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(3)
public class LegacyLibraryCardMigrator implements CommandLineRunner {

    private final CustomerRepository customerRepository;

    @Override
    @Transactional
    public void run(String... args) {
        int migrated = 0;
        for (CustomerEntity customer : customerRepository.findAll()) {
            if (customer.getUser() == null) {
                continue;
            }
            String current = customer.getLibraryCardNo();
            if (current != null && CustomerEntity.LIBRARY_CARD_PATTERN.matcher(current).matches()) {
                continue;
            }
            customer.setLibraryCardNo(null);
            customer.assignLibraryCardNoIfMissing();
            customerRepository.save(customer);
            log.info("Cấp lại mã thẻ thư viện {} -> {}", current, customer.getLibraryCardNo());
            migrated++;
        }
        if (migrated > 0) {
            log.warn("Đã cấp lại {} mã thẻ thư viện theo cấu trúc LIB-<năm>-<mã độc giả>.", migrated);
        }
    }
}
