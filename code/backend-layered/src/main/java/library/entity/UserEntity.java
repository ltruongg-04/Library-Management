package library.entity;

import jakarta.persistence.*;
import library.common.base.BaseEntity;
import lombok.*;

@Entity
@Table(name = "users")
@org.hibernate.annotations.Check(name = "chk_users_1", constraints = "failed_login_attempts >= 0")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserEntity extends BaseEntity {

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "email", nullable = false, unique = true, length = 150)
    private String email;

    @Column(name = "password", nullable = false)
    private String password;

    @Column(name = "phone", length = 15)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    @Builder.Default
    private Role role = Role.CUSTOMER;

    @Column(name = "active", nullable = false)
    @Builder.Default
    @org.hibernate.annotations.ColumnDefault("1")
    private boolean active = true;

    @Column(name = "last_login")
    private java.time.LocalDateTime lastLogin;

    @Column(name = "activation_token", length = 100)
    private String activationToken;

    @Column(name = "activation_token_expires_at")
    private java.time.LocalDateTime activationTokenExpiresAt;

    @Column(name = "failed_login_attempts", nullable = false)
    @Builder.Default
    @org.hibernate.annotations.ColumnDefault("0")
    private int failedLoginAttempts = 0;

    @Column(name = "locked_until")
    private java.time.LocalDateTime lockedUntil;

    public enum Role {
        CUSTOMER,
        USER,
        LIBRARIAN,
        ADMIN
    }

    // ===== Trạng thái tài khoản (xác thực do AuthService đảm nhiệm) =====

    /** Tài khoản đang bị tạm khóa do đăng nhập sai nhiều lần. */
    public boolean isLocked() {
        return lockedUntil != null && lockedUntil.isAfter(java.time.LocalDateTime.now());
    }

    /** Kích hoạt tài khoản từ liên kết email, hoặc quản trị viên mở khóa. */
    public void activate() {
        active = true;
        activationToken = null;
        activationTokenExpiresAt = null;
        failedLoginAttempts = 0;
        lockedUntil = null;
    }

    /** Quản trị viên khóa tài khoản; token kích hoạt còn hiệu lực bị hủy để người dùng không tự mở lại. */
    public void lock() {
        active = false;
        activationToken = null;
        activationTokenExpiresAt = null;
    }

    /** Đăng nhập thành công: đặt lại số lần sai và ghi thời điểm đăng nhập. */
    public void recordSuccessfulLogin() {
        failedLoginAttempts = 0;
        lockedUntil = null;
        lastLogin = java.time.LocalDateTime.now();
    }
}
