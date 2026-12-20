package library.service;

public interface BorrowOrderExpirationService {
    void cancelUnpaidVnPayOrders();
    void cancelUnapprovedOrders();
}
