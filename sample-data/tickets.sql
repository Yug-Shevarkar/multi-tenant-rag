CREATE TABLE tickets (id INT PRIMARY KEY, subject VARCHAR(200), resolution VARCHAR(500), updated_at TIMESTAMP);
INSERT INTO tickets VALUES (1, 'Refund not received', 'Refunds are credited within 7 working days.', TIMESTAMP '2026-11-02 10:00:00');
INSERT INTO tickets VALUES (2, 'Cannot reset password', 'Use the Forgot Password link.', TIMESTAMP '2026-11-05 12:30:00');
