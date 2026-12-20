package library.mapper;

import library.dto.reservation.ReservationResponse;
import library.entity.ReservationEntity;
import library.entity.ReservationStatus;
import library.service.FileStorageService;
import library.service.impl.helper.ReservationQueueHelper;
import org.springframework.stereotype.Component;

@Component
public class ReservationMapper {

    private final FileStorageService fileStorageService;

    public ReservationMapper(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    public ReservationResponse toReservationResponse(ReservationEntity reservation, long queuePosition) {
        if (reservation == null) return null;

        return ReservationResponse.builder()
                .id(reservation.getId())
                .bookId(reservation.getBook() != null ? reservation.getBook().getId() : null)
                .bookTitle(reservation.getBook() != null ? reservation.getBook().getTitle() : null)
                .coverImage(reservation.getBook() != null ? fileStorageService.resolveFullUrl(reservation.getBook().getImageUrl()) : null)
                .reservationDate(reservation.getReservationDate())
                .status(reservation.getStatus())
                .queuePosition(queuePosition)
                .holdUntil(reservation.getStatus() == ReservationStatus.NOTIFIED && reservation.getNotifiedAt() != null
                        ? reservation.getNotifiedAt().plusDays(ReservationQueueHelper.HOLD_DAYS)
                        : null)
                .build();
    }
}
