package library.dto.reservation;

import library.entity.ReservationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReservationResponse {
    private Integer id;
    private Integer bookId;
    private String bookTitle;
    private String coverImage;
    private LocalDateTime reservationDate;
    private ReservationStatus status;
    private Long queuePosition;
    /** Hạn giữ bản sao Giữ chỗ cho người được thông báo (QT-27); chỉ có khi lượt ở trạng thái Đã thông báo. */
    private LocalDateTime holdUntil;
}
