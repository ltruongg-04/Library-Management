package library.config;

import library.common.utils.CopyCodeUtil;
import library.entity.BookCopyEntity;
import library.repository.BookCopyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Chuyển mã của các bản sao tạo qua phiếu nhập kho trước đây (dạng BC-{mã sách}-XXXXXX) sang cấu trúc
 * chung B{mã sách}-XXXXXX theo QT-02 và Bảng 3.34. Nhãn QR của những bản sao này cần được in lại.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(2)
public class LegacyCopyCodeMigrator implements CommandLineRunner {

    private static final String LEGACY_PREFIX = "BC-";

    private final BookCopyRepository bookCopyRepository;

    @Override
    @Transactional
    public void run(String... args) {
        List<BookCopyEntity> legacyCopies = bookCopyRepository.findByBarcodeStartingWith(LEGACY_PREFIX);
        if (legacyCopies.isEmpty()) {
            return;
        }

        Set<String> issued = new HashSet<>();
        int migrated = 0;
        for (BookCopyEntity copy : legacyCopies) {
            if (copy.getBook() == null) {
                log.warn("Bỏ qua bản sao {} vì không còn đầu sách", copy.getBarcode());
                continue;
            }
            String oldCode = copy.getBarcode();
            String newCode = CopyCodeUtil.generateUnique(copy.getBook().getId(), bookCopyRepository::existsByBarcode, issued);
            copy.setBarcode(newCode);
            bookCopyRepository.save(copy);
            log.info("Đổi mã bản sao {} -> {}", oldCode, newCode);
            migrated++;
        }
        log.warn("Đã đổi {} mã bản sao dạng BC- sang dạng B<mã sách>-XXXXXX. Cần in lại nhãn QR cho các bản sao này.",
                migrated);
    }
}
