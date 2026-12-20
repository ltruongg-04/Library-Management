package library.controller.admin;

import library.common.base.ApiResponse;
import library.dto.admin.AdminCustomerLookupResponseDto;
import library.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/customers")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') or hasAuthority('borrow.approve')")
public class AdminCustomerController {

    private final CustomerService customerService;

    @GetMapping("/lookup")
    public ResponseEntity<ApiResponse<AdminCustomerLookupResponseDto>> lookupCustomer(@RequestParam String query) {
        return customerService.lookupByCardOrPhone(query)
                .map(dto -> ResponseEntity.ok(ApiResponse.success("Tìm thấy độc giả", dto)))
                .orElseGet(() -> ResponseEntity.badRequest()
                        .body(ApiResponse.error("Không tìm thấy độc giả với mã hoặc số điện thoại: " + query)));
    }
}
