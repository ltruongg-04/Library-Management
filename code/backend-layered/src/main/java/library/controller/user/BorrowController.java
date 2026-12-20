package library.controller.user;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import library.common.base.ApiResponse;
import library.dto.borrow.BorrowExtensionRequestDto;
import library.dto.borrow.BorrowHistoryResponseDto;
import library.dto.borrow.BorrowOrderDetailResponseDto;
import library.dto.borrow.BorrowRequestDto;
import library.dto.borrow.BorrowResponseDto;
import library.service.BorrowOrderService;
import library.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Validated
@RestController("userBorrowController")
@RequestMapping("/api/user/borrow")
@RequiredArgsConstructor
public class BorrowController {

    private final BorrowOrderService borrowOrderService;
    private final CustomerService customerService;

    @PostMapping
    public ResponseEntity<ApiResponse<BorrowResponseDto>> createBorrowOrder(
            @Valid @RequestBody BorrowRequestDto request,
            HttpServletRequest httpRequest) {
        BorrowResponseDto response = borrowOrderService.createBorrowOrder(customerService.getCurrentUserId(), request, httpRequest);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Đặt mượn sách thành công", response));
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<List<BorrowHistoryResponseDto>>> getBorrowHistory() {
        List<BorrowHistoryResponseDto> history = borrowOrderService.getBorrowHistory(customerService.getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success("Lấy lịch sử mượn sách thành công", history));
    }

    @GetMapping("/history/{orderCode}")
    public ResponseEntity<ApiResponse<BorrowOrderDetailResponseDto>> getBorrowOrderDetail(@PathVariable String orderCode) {
        BorrowOrderDetailResponseDto detail = borrowOrderService.getBorrowOrderDetail(orderCode, customerService.getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success("Lấy chi tiết phiếu mượn thành công", detail));
    }

    @PostMapping("/{orderCode}/renew")
    public ResponseEntity<ApiResponse<BorrowResponseDto>> renewBorrowOrder(
            @PathVariable String orderCode,
            @Valid @RequestBody BorrowExtensionRequestDto request,
            HttpServletRequest httpRequest) {
        BorrowResponseDto response = borrowOrderService.renewBorrowOrder(orderCode, customerService.getCurrentUserId(), request, httpRequest);
        return ResponseEntity.ok(ApiResponse.success("Yêu cầu gia hạn đã được xử lý", response));
    }

    @PostMapping("/{orderCode}/cancel")
    public ResponseEntity<ApiResponse<Void>> cancelBorrowOrder(@PathVariable String orderCode) {
        borrowOrderService.cancelBorrowOrder(orderCode, customerService.getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success("Huỷ phiếu mượn thành công", null));
    }
}
