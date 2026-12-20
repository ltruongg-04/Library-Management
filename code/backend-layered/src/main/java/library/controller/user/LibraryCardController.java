package library.controller.user;

import library.common.base.ApiResponse;
import library.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Cung cấp mã thẻ thư viện của độc giả đang đăng nhập để hiển thị thành mã QR trên thẻ.
 */
@RestController
@RequestMapping("/api/user/library-card")
@RequiredArgsConstructor
public class LibraryCardController {

    private final CustomerService customerService;

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, String>>> getMyLibraryCard() {
        return ResponseEntity.ok(ApiResponse.success("Lấy thông tin thẻ thư viện thành công", customerService.getMyLibraryCard()));
    }
}
