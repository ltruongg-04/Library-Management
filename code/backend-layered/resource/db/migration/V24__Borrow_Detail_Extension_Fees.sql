-- QT-17, QT-18: phí gia hạn và phạt những ngày trễ trước khi gia hạn được ghi theo từng cuốn,
-- để được thu khi cuốn đó được trả (trước đây chỉ cộng vào tổng phí của phiếu nên không bao giờ được thu).
ALTER TABLE borrow_order_details ADD COLUMN extension_fee DECIMAL(10, 2) NOT NULL DEFAULT 0;
ALTER TABLE borrow_order_details ADD COLUMN carried_late_fee DECIMAL(10, 2) NOT NULL DEFAULT 0;
