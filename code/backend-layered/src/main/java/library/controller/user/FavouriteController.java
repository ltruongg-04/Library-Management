package library.controller.user;

import library.dto.response.BookListResponse;
import library.service.CustomerService;
import library.service.FavouriteService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/api/favourites")
@RequiredArgsConstructor
public class FavouriteController {

    private final FavouriteService favouriteService;
    private final CustomerService customerService;

    @PostMapping("/{bookId}")
    public void addFavourite(@PathVariable Integer bookId) {
        favouriteService.addFavourite(customerService.getCurrentCustomerId(), bookId);
    }

    @DeleteMapping("/{bookId}")
    public void removeFavourite(@PathVariable Integer bookId) {
        favouriteService.removeFavourite(customerService.getCurrentCustomerId(), bookId);
    }

    @GetMapping("/{bookId}/check")
    public boolean checkFavourite(@PathVariable Integer bookId) {
        try {
            return favouriteService.isFavourite(customerService.getCurrentCustomerId(), bookId);
        } catch (Exception e) {
            return false;
        }
    }

    @GetMapping
    public Page<BookListResponse> getFavourites(Pageable pageable) {
        return favouriteService.getFavouritesByCustomer(customerService.getCurrentCustomerId(), pageable);
    }
}
