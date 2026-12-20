package library.controller.admin;

import library.dto.SystemLogDTO;
import library.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Validated
@RestController
@RequestMapping("/api/admin/system-logs")
@RequiredArgsConstructor
public class SystemLogController {

    private final SystemLogService systemLogService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<Page<SystemLogDTO>> getSystemLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(systemLogService.getSystemLogs(PageRequest.of(page, size)));
    }

    @PostMapping("/export-event")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<Void> logExportEvent(@RequestBody Map<String, String> request) {
        String format = request.getOrDefault("format", "unknown");
        String details = "Admin đã xuất dữ liệu nhật ký hệ thống ra định dạng " + format.toUpperCase();
        systemLogService.logAction("Xuất dữ liệu", details);
        return ResponseEntity.ok().build();
    }
}
