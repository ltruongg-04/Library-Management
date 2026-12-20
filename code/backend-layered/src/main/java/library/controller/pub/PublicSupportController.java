package library.controller.pub;

import jakarta.validation.Valid;
import library.common.base.ApiResponse;
import library.dto.request.SupportRequestDto;
import library.service.SupportRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/api/public/support-requests")
@RequiredArgsConstructor
public class PublicSupportController {

    private final SupportRequestService supportRequestService;

    @PostMapping
    public ResponseEntity<ApiResponse<Void>> createSupportRequest(@Valid @RequestBody SupportRequestDto request) {
        supportRequestService.createSupportRequest(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Yêu cầu hỗ trợ đã được gửi thành công. Chúng tôi sẽ phản hồi sớm nhất qua email.", null));
    }
}
