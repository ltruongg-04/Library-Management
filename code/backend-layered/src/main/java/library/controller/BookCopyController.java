package library.controller;

import library.dto.request.BookCopyRequest;
import library.dto.response.BookCopyResponse;
import library.service.BookCopyService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/admin/books")
@RequiredArgsConstructor
public class BookCopyController {

    private final BookCopyService bookCopyService;

    @GetMapping("/{bookId}/copies")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<List<BookCopyResponse>> getCopies(@PathVariable Integer bookId) {
        return ResponseEntity.ok(bookCopyService.getCopiesByBookId(bookId));
    }

    @PostMapping("/{bookId}/copies")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('books.edit-book')")
    public ResponseEntity<List<BookCopyResponse>> addCopies(@PathVariable Integer bookId, @RequestParam(defaultValue = "1") int quantity) {
        if (quantity <= 0) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(bookCopyService.addCopies(bookId, quantity));
    }

    @GetMapping("/copies/lookup")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<BookCopyResponse> lookupCopyByBarcode(@RequestParam String barcode) {
        return ResponseEntity.ok(bookCopyService.getCopyByBarcode(barcode));
    }

    @PutMapping("/copies/{copyId}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('books.edit-book')")
    public ResponseEntity<BookCopyResponse> updateCopy(@PathVariable Integer copyId, @RequestBody BookCopyRequest request) {
        return ResponseEntity.ok(bookCopyService.updateCopy(copyId, request));
    }

    @DeleteMapping("/copies/{copyId}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('books.edit-book')")
    public ResponseEntity<Void> deleteCopy(@PathVariable Integer copyId) {
        bookCopyService.deleteCopy(copyId);
        return ResponseEntity.ok().build();
    }
}

