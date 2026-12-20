-- V25: áp ràng buộc CHECK và giá trị mặc định (DEFAULT) lên CSDL đã tồn tại.
-- Chỉ mục và UNIQUE được Hibernate (ddl-auto: update) tự tạo khi khởi động; CHECK và DEFAULT thì không,
-- nên cần chạy tệp này một lần trên CSDL cũ (Flyway đang tắt: chạy tay bằng mysql client).
-- Yêu cầu MySQL 8.0.16+ (CHECK được kiểm tra thực sự).

ALTER TABLE book_copies ALTER COLUMN status SET DEFAULT 'AVAILABLE';
ALTER TABLE book_return_details ADD CONSTRAINT chk_book_return_details_1 CHECK (fine_amount IS NULL OR fine_amount >= 0);
ALTER TABLE book_returns ADD CONSTRAINT chk_book_returns_1 CHECK (overdue_days IS NULL OR overdue_days >= 0);
ALTER TABLE book_returns ADD CONSTRAINT chk_book_returns_2 CHECK (total_fine_amount IS NULL OR total_fine_amount >= 0);
ALTER TABLE books ADD CONSTRAINT chk_books_1 CHECK (deposit_price IS NULL OR deposit_price >= 0);
ALTER TABLE books ADD CONSTRAINT chk_books_2 CHECK (available_quantity IS NULL OR available_quantity >= 0);
ALTER TABLE books ADD CONSTRAINT chk_books_3 CHECK (total_quantity IS NULL OR total_quantity >= 0);
ALTER TABLE books ALTER COLUMN is_deleted SET DEFAULT 0;
ALTER TABLE borrow_order_details ADD CONSTRAINT chk_borrow_order_details_1 CHECK (rental_fee IS NULL OR rental_fee >= 0);
ALTER TABLE borrow_order_details ADD CONSTRAINT chk_borrow_order_details_2 CHECK (deposit_price IS NULL OR deposit_price >= 0);
ALTER TABLE borrow_order_details ADD CONSTRAINT chk_borrow_order_details_3 CHECK (extension_fee IS NULL OR extension_fee >= 0);
ALTER TABLE borrow_order_details ADD CONSTRAINT chk_borrow_order_details_4 CHECK (carried_late_fee IS NULL OR carried_late_fee >= 0);
ALTER TABLE borrow_orders ADD CONSTRAINT chk_borrow_orders_1 CHECK (total_deposit IS NULL OR total_deposit >= 0);
ALTER TABLE borrow_orders ADD CONSTRAINT chk_borrow_orders_2 CHECK (total_fee IS NULL OR total_fee >= 0);
ALTER TABLE borrow_orders ALTER COLUMN status SET DEFAULT 'PENDING';
ALTER TABLE borrowing_policies ADD CONSTRAINT chk_borrowing_policies_1 CHECK (max_books IS NULL OR max_books > 0);
ALTER TABLE borrowing_policies ADD CONSTRAINT chk_borrowing_policies_2 CHECK (max_borrow_days IS NULL OR max_borrow_days > 0);
ALTER TABLE borrowing_policies ADD CONSTRAINT chk_borrowing_policies_3 CHECK (max_extensions IS NULL OR max_extensions >= 0);
ALTER TABLE borrowing_policies ADD CONSTRAINT chk_borrowing_policies_4 CHECK (rental_fee_per_day IS NULL OR rental_fee_per_day >= 0);
ALTER TABLE borrowing_policies ADD CONSTRAINT chk_borrowing_policies_5 CHECK (overdue_fine_per_day IS NULL OR overdue_fine_per_day >= 0);
ALTER TABLE borrowing_policies ADD CONSTRAINT chk_borrowing_policies_6 CHECK (damage_fee_percent IS NULL OR damage_fee_percent BETWEEN 0 AND 100);
ALTER TABLE borrowing_policies ADD CONSTRAINT chk_borrowing_policies_7 CHECK (lost_book_multiplier IS NULL OR lost_book_multiplier >= 0);
ALTER TABLE fines ADD CONSTRAINT chk_fines_1 CHECK (amount >= 0);
ALTER TABLE fines ALTER COLUMN status SET DEFAULT 'UNPAID';
ALTER TABLE membership_tiers ADD CONSTRAINT chk_membership_tiers_1 CHECK (discount_percent BETWEEN 0 AND 100);
ALTER TABLE membership_tiers ADD CONSTRAINT chk_membership_tiers_2 CHECK (max_borrow_books > 0);
ALTER TABLE membership_tiers ADD CONSTRAINT chk_membership_tiers_3 CHECK (max_borrow_days > 0);
ALTER TABLE membership_tiers ADD CONSTRAINT chk_membership_tiers_4 CHECK (min_points >= 0);
ALTER TABLE payments ADD CONSTRAINT chk_payments_1 CHECK (amount IS NULL OR amount >= 0);
ALTER TABLE payments ALTER COLUMN payment_status SET DEFAULT 'PENDING';
ALTER TABLE reservations ALTER COLUMN is_deleted SET DEFAULT 0;
ALTER TABLE reservations ALTER COLUMN status SET DEFAULT 'PENDING';
ALTER TABLE reviews ADD CONSTRAINT chk_reviews_1 CHECK (rating BETWEEN 1 AND 5);
ALTER TABLE reviews ALTER COLUMN status SET DEFAULT 'VISIBLE';
ALTER TABLE stock_receipt_details ADD CONSTRAINT chk_stock_receipt_details_1 CHECK (quantity > 0);
ALTER TABLE stock_receipt_details ADD CONSTRAINT chk_stock_receipt_details_2 CHECK (unit_price IS NULL OR unit_price >= 0);
ALTER TABLE users ADD CONSTRAINT chk_users_1 CHECK (failed_login_attempts >= 0);
ALTER TABLE users ALTER COLUMN active SET DEFAULT 1;
ALTER TABLE users ALTER COLUMN failed_login_attempts SET DEFAULT 0;

-- Khóa ngoại tới books cho các cột book_id mà entity dùng @NotFound(IGNORE).
-- Sách được xóa mềm (is_deleted) nên dòng books luôn còn; Hibernate không tự sinh khóa ngoại
-- khi có @NotFound, vì vậy khóa ngoại được tạo tại đây.
ALTER TABLE book_copies ADD CONSTRAINT fk_book_copies_book FOREIGN KEY (book_id) REFERENCES books (id);
ALTER TABLE reviews ADD CONSTRAINT fk_reviews_book FOREIGN KEY (book_id) REFERENCES books (id);
ALTER TABLE book_visits ADD CONSTRAINT fk_book_visits_book FOREIGN KEY (book_id) REFERENCES books (id);
