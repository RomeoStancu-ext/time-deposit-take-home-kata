-- Demo data so the API returns something out of the box.
INSERT INTO timeDeposits (id, planType, days, balance) VALUES
    (1, 'basic',   45,  12000.00),
    (2, 'student', 200,  5000.00),
    (3, 'premium', 60,  25000.00),
    (4, 'student', 400,  3000.00),
    (5, 'basic',   20,   1000.00);

INSERT INTO withdrawals (id, timeDepositId, amount, date) VALUES
    (1, 1, 200.00, DATE '2024-03-01'),
    (2, 1, 100.00, DATE '2024-04-15'),
    (3, 3, 500.00, DATE '2024-05-20');

-- Explicit ids were inserted, so move the identity sequences past them.
SELECT setval(pg_get_serial_sequence('timeDeposits', 'id'), (SELECT MAX(id) FROM timeDeposits));
SELECT setval(pg_get_serial_sequence('withdrawals', 'id'), (SELECT MAX(id) FROM withdrawals));
