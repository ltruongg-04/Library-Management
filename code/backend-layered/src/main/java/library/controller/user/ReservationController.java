package library.controller.user;

import jakarta.validation.Valid;
import library.dto.reservation.ReservationRequest;
import library.dto.reservation.ReservationResponse;
import library.service.CustomerService;
import library.service.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;
    private final CustomerService customerService;

    @PostMapping
    public ReservationResponse createReservation(@Valid @RequestBody ReservationRequest request) {
        return reservationService.createReservation(request, customerService.getCurrentCustomerId());
    }

    @GetMapping("/me")
    public Page<ReservationResponse> getMyReservations(Pageable pageable) {
        return reservationService.getMyReservations(customerService.getCurrentCustomerId(), pageable);
    }

    @DeleteMapping("/{id}")
    public void cancelReservation(@PathVariable Integer id) {
        reservationService.cancelReservation(id, customerService.getCurrentCustomerId());
    }
}
