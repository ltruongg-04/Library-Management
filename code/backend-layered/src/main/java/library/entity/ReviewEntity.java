package library.entity;

import jakarta.persistence.*;
import library.common.base.BaseEntity;
import lombok.*;

@Entity
@Table(name = "reviews",
    indexes = {
        @Index(name = "idx_reviews_book_status", columnList = "book_id,status")
    })
@org.hibernate.annotations.Check(name = "chk_reviews_1", constraints = "rating BETWEEN 1 AND 5")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewEntity extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "book_id", nullable = false)
    @org.hibernate.annotations.NotFound(action = org.hibernate.annotations.NotFoundAction.IGNORE)
    private BookEntity book;

    @Column(name = "rating", nullable = false)
    private Integer rating;

    @Column(name = "comment", columnDefinition = "TEXT")
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    @org.hibernate.annotations.ColumnDefault("'VISIBLE'")
    private ReviewStatus status = ReviewStatus.VISIBLE;

    @Column(name = "hide_reason")
    private String hideReason;
}
