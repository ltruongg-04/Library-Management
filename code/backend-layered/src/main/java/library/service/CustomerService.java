package library.service;

import library.dto.admin.AdminCustomerLookupResponseDto;

import java.util.Map;
import java.util.Optional;

/**
 * Xác định người dùng, độc giả đang đăng nhập và tra cứu hồ sơ độc giả.
 */
public interface CustomerService {
    Integer getCurrentUserId();
    Integer getCurrentCustomerId();
    Map<String, String> getMyLibraryCard();
    Optional<AdminCustomerLookupResponseDto> lookupByCardOrPhone(String query);
}
