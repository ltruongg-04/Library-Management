package library.service.impl;

import library.common.exception.CustomBusinessException;
import library.dto.admin.AdminCustomerLookupResponseDto;
import library.entity.CustomerEntity;
import library.entity.UserEntity;
import library.repository.CustomerRepository;
import library.repository.UserRepository;
import library.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerServiceImpl implements CustomerService {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;

    @Override
    public Integer getCurrentUserId() {
        return getCurrentUser().getId();
    }

    @Override
    public Integer getCurrentCustomerId() {
        return getCurrentCustomer().getId();
    }

    @Override
    @Transactional
    public Map<String, String> getMyLibraryCard() {
        CustomerEntity customer = getCurrentCustomer();
        // Hồ sơ tạo trước khi có chức năng thẻ sẽ được cấp mã ở lần xem thẻ đầu tiên
        if (customer.getLibraryCardNo() == null || customer.getLibraryCardNo().isBlank()) {
            customer.assignLibraryCardNoIfMissing();
            customerRepository.save(customer);
        }
        return Map.of("libraryCardNo", customer.getLibraryCardNo(), "fullName", customer.getFullName());
    }

    @Override
    public Optional<AdminCustomerLookupResponseDto> lookupByCardOrPhone(String query) {
        return customerRepository.findByLibraryCardNoOrPhone(query).map(customer -> AdminCustomerLookupResponseDto.builder()
                .id(customer.getId())
                .fullName(customer.getFullName())
                .phone(customer.getPhone())
                .email(customer.getUser() != null ? customer.getUser().getEmail() : null)
                .libraryCardNo(customer.getLibraryCardNo())
                .isGuest(customer.getUser() == null)
                .build());
    }

    private UserEntity getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new CustomBusinessException("Bạn chưa được xác thực", HttpStatus.UNAUTHORIZED);
        }
        return userRepository.findByEmail(authentication.getPrincipal().toString())
                .orElseThrow(() -> new CustomBusinessException("Không tìm thấy người dùng", HttpStatus.NOT_FOUND));
    }

    private CustomerEntity getCurrentCustomer() {
        return customerRepository.findByUserId(getCurrentUser().getId())
                .orElseThrow(() -> new CustomBusinessException("Không tìm thấy hồ sơ độc giả", HttpStatus.NOT_FOUND));
    }
}
