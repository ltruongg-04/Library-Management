-- Đồng bộ trạng thái bản sao với Bảng 2.9 của báo cáo:
-- AVAILABLE (Sẵn sàng), ON_HOLD (Tạm giữ), BORROWED (Đang mượn), RESERVED (Giữ chỗ), DAMAGED (Hư hỏng), LOST (Mất).
-- Trạng thái MAINTENANCE cũ bị bỏ: trước đây nó được dùng chung cho cả "tạm giữ phiếu online" và "sách trả về bị hư hỏng".

-- 1. Hibernate có thể đã tạo cột status dạng ENUM của MySQL, không chứa giá trị ON_HOLD; chuyển sang VARCHAR.
ALTER TABLE book_copies MODIFY COLUMN status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE';

-- 2. Bản sao MAINTENANCE đang gắn với một phiếu online chưa giao sách (Chờ duyệt / Chờ nhận sách) -> Tạm giữ.
UPDATE book_copies bc
JOIN borrow_order_details d ON d.book_copy_id = bc.id AND d.status = 'BORROWING'
JOIN borrow_orders o ON o.id = d.borrow_order_id AND o.status IN ('PENDING', 'READY')
SET bc.status = 'ON_HOLD'
WHERE bc.status = 'MAINTENANCE';

-- 3. Các bản sao MAINTENANCE còn lại là sách trả về bị hư hỏng -> Hư hỏng.
UPDATE book_copies SET status = 'DAMAGED' WHERE status = 'MAINTENANCE';

-- 4. QT-22: phiếu Đang mượn đã qua hạn trả chuyển sang Quá hạn.
UPDATE borrow_orders SET status = 'OVERDUE' WHERE status = 'BORROWED' AND due_date < CURRENT_DATE;
