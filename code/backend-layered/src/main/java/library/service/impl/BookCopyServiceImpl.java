package library.service.impl;

import library.dto.request.BookCopyRequest;
import library.dto.response.BookCopyResponse;
import library.entity.BookCopyEntity;
import library.entity.BookCopyStatus;
import library.entity.BookEntity;
import library.repository.BookCopyRepository;
import library.repository.BookRepository;
import library.service.BookCopyService;
import library.service.CacheInvalidationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

import library.common.constant.ErrorMessages;
import library.common.utils.CopyCodeUtil;
import library.common.exception.CustomBusinessException;
import org.springframework.http.HttpStatus;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookCopyServiceImpl implements BookCopyService {

    private final BookCopyRepository bookCopyRepository;
    private final BookRepository bookRepository;
    private final CacheInvalidationService cacheInvalidationService;
    private final library.repository.BorrowOrderDetailRepository borrowOrderDetailRepository;

    /**
     * Các trạng thái thủ thư được đổi thủ công (Bảng 2.9). Đang mượn, Tạm giữ và Giữ chỗ
     * chỉ do nghiệp vụ mượn/trả/đặt giữ thiết lập, để bản sao luôn khớp với phiếu.
     */
    @Override
    public List<BookCopyResponse> getCopiesByBookId(Integer bookId) {
        return bookCopyRepository.findByBookId(bookId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public BookCopyResponse addCopy(Integer bookId) {
        return addCopies(bookId, 1).get(0);
    }

    @Override
    @Transactional
    public List<BookCopyResponse> addCopies(Integer bookId, int quantity) {
        BookEntity book = bookRepository.findById(bookId)
                .orElseThrow(() -> new CustomBusinessException(ErrorMessages.NOT_FOUND_BOOK, HttpStatus.NOT_FOUND));

        List<BookCopyEntity> newCopies = new java.util.ArrayList<>();
        java.util.Set<String> issued = new java.util.HashSet<>();
        for (int i = 0; i < quantity; i++) {
            String barcode = CopyCodeUtil.generateUnique(bookId, bookCopyRepository::existsByBarcode, issued);

            BookCopyEntity copy = BookCopyEntity.builder()
                    .book(book)
                    .barcode(barcode)
                    .status(BookCopyStatus.AVAILABLE)
                    .build();
            newCopies.add(copy);
        }

        List<BookCopyEntity> savedCopies = bookCopyRepository.saveAll(newCopies);
        cacheInvalidationService.evictBookCaches();
        return savedCopies.stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public BookCopyResponse updateCopy(Integer copyId, BookCopyRequest request) {
        BookCopyEntity copy = bookCopyRepository.findById(copyId)
                .orElseThrow(() -> new CustomBusinessException(ErrorMessages.NOT_FOUND_BOOK_COPY, HttpStatus.NOT_FOUND));


        BookCopyStatus oldStatus = copy.getStatus();
        BookCopyStatus newStatus = request.getStatus();

        if (request.getConditionNote() != null) {
            copy.setConditionNote(request.getConditionNote());
        }

        if (newStatus != null && oldStatus != newStatus) {
            copy.changeStatusManually(newStatus);
        }

        copy = bookCopyRepository.save(copy);
        cacheInvalidationService.evictBookCaches();
        return mapToResponse(copy);
    }

    @Override
    @Transactional
    public void deleteCopy(Integer copyId) {
        BookCopyEntity copy = bookCopyRepository.findById(copyId)
                .orElseThrow(() -> new CustomBusinessException(ErrorMessages.NOT_FOUND_BOOK_COPY, HttpStatus.NOT_FOUND));
        // Mục 3.7.2: bản sao đã có lịch sử lưu thông không bị xóa để giữ lịch sử và không cấp lại mã;
        // khi sách mất hoặc hỏng, chuyển sang trạng thái tương ứng thay vì xóa
        if (borrowOrderDetailRepository.existsByBookCopyId(copyId)) {
            throw new CustomBusinessException(
                    "Bản sao đã có lịch sử mượn trả nên không thể xóa. Hãy chuyển sang trạng thái Hư hỏng hoặc Mất.",
                    HttpStatus.BAD_REQUEST);
        }
        bookCopyRepository.delete(copy);
        cacheInvalidationService.evictBookCaches();
    }

    @Override
    public BookCopyResponse getCopyByBarcode(String barcode) {
        String code = library.common.utils.CopyCodeUtil.normalize(barcode);
        if (code.isEmpty()) {
            throw new CustomBusinessException(ErrorMessages.QR_CODE_INVALID, HttpStatus.BAD_REQUEST);
        }
        BookCopyEntity copy = bookCopyRepository.findByBarcode(code)
                .orElseThrow(() -> new CustomBusinessException(ErrorMessages.QR_CODE_NOT_FOUND + code, HttpStatus.NOT_FOUND));
        return mapToResponse(copy);
    }

    private BookCopyResponse mapToResponse(BookCopyEntity entity) {
        return BookCopyResponse.builder()
                .id(entity.getId())
                .bookId(entity.getBook().getId())
                .bookTitle(entity.getBook().getTitle())
                .barcode(entity.getBarcode())
                .status(entity.getStatus())
                .conditionNote(entity.getConditionNote())
                .build();
    }
}
