package library.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardStatsResponse {
    private long booksBorrowedToday;
    private long pendingApprovals;
    private long overdueBooks;
    private long totalBooks;
    private long totalAvailableBooks;
    private long totalCustomers;
    private long totalBorrowOrders;
    /** Tổng số bản sao và số bản sao đang được mượn (khác với số đầu sách totalBooks). */
    private long totalCopies;
    private long borrowedCopies;
    /** Số bản sao theo từng trạng thái của Bảng 2.9, khóa là tên trạng thái (AVAILABLE, ON_HOLD, …). */
    private java.util.Map<String, Long> copyStatusCounts;
    /** Doanh thu tháng hiện tại (VNĐ). */
    private long revenueThisMonth;
    private List<RecentActivityDto> recentActivities;
    private List<CategoryStatDto> categories;
    private List<BorrowedBookDto> borrowedBooks;
    private List<MonthlyTrendDto> monthlyTrends;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentActivityDto {
        private String orderCode;
        private String customerName;
        private String bookTitle;
        private String status;
        private String createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CategoryStatDto {
        private String label;
        private long value;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BorrowedBookDto {
        private String title;
        private String author;
        private long borrows;
        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyTrendDto {
        private String month;
        private long borrowed;
        private long returned;
        private long overdue;
        private long revenue;
    }
}
