package library.service.impl;

import library.repository.BorrowOrderRepository;
import library.service.CacheInvalidationService;
import library.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import library.service.OverdueBorrowOrderService;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * QT-22: phiếu chuyển sang Quá hạn ngay khi qua hạn trả, không đợi đến lúc trả sách.
 * Chạy lúc 00:05 mỗi ngày và một lần khi khởi động để bù cho thời gian máy chủ tắt.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OverdueBorrowOrderServiceImpl implements OverdueBorrowOrderService {

    private final BorrowOrderRepository borrowOrderRepository;
    private final SystemLogService systemLogService;
    private final CacheInvalidationService cacheInvalidationService;

    @Override
    @Transactional
    public void markOverdueOrders() {
        int updated = borrowOrderRepository.markOverdueOrders(LocalDate.now());
        if (updated > 0) {
            systemLogService.logAction("Chuyển phiếu quá hạn",
                    "Tự động chuyển " + updated + " phiếu mượn đã qua hạn trả sang trạng thái Quá hạn");
            cacheInvalidationService.evictDashboardCaches();
            log.info("Marked {} borrow orders as OVERDUE.", updated);
        }
    }
}
