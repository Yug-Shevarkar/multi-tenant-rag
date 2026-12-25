CREATE TABLE tickets (
                         id INT PRIMARY KEY,
                         subject VARCHAR(200),
                         resolution VARCHAR(500),
                         updated_at TIMESTAMP
);

INSERT INTO tickets VALUES
                        (1, 'Refund not received', 'Refunds are credited within 7 working days.', '2026-11-02 10:00:00'),
                        (2, 'Cannot reset password', 'Use the Forgot Password link.', '2026-11-05 12:30:00'),
                        (3, 'Damaged item delivered', 'A free replacement is sent after photo proof.', '2026-11-09 09:15:00');

-- demo account that can only read
CREATE USER legacy_reader WITH PASSWORD 'reader123';
GRANT SELECT ON tickets TO legacy_reader;