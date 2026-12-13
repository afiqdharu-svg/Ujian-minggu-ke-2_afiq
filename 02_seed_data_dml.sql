-- 02_seed_data_dml.sql
-- Modul 11: Seeding Data Uji (4 nasabah, 4 rekening, 6 riwayat transaksi)

INSERT INTO customers (cif_number, full_name, email, phone_number, id_card_number, status)
VALUES
    ('CIF-2026-001', 'Budi Santoso', 'budi.santoso@bank.com', '081234567890', '3171012345670001', 'ACTIVE'),
    ('CIF-2026-002', 'Siti Aminah', 'siti.aminah@bank.com', '081298765432', '3171012345670002', 'ACTIVE'),
    ('CIF-2026-003', 'Rudi Hermawan', 'rudi.h@bank.com', '081311223344', '3171012345670003', 'ACTIVE'),
    ('CIF-2026-004', 'Dormant Account Holder', 'dormant@bank.com', '081399887766', '3171012345670004', 'BLOCKED')
ON CONFLICT (cif_number) DO NOTHING;

INSERT INTO accounts (account_number, customer_id, product_type, balance, currency, status)
VALUES
    ('1122334455', 1, 'SAVINGS', 50000000.00, 'IDR', 'ACTIVE'),
    ('9988776655', 2, 'SAVINGS', 10000000.00, 'IDR', 'ACTIVE'),
    ('5544332211', 3, 'SAVINGS',  2000000.00, 'IDR', 'ACTIVE'),
    ('7788990011', 4, 'SAVINGS',   500000.00, 'IDR', 'BLOCKED')
ON CONFLICT (account_number) DO NOTHING;

INSERT INTO transactions (reference_number, source_account, destination_account, amount, admin_fee, channel, status, failure_reason, created_at)
VALUES
    ('TRX-2026-0001', '1122334455', '9988776655',  5000000.00, 2500.00, 'MOBILE_BANKING',   'SUCCESS', NULL,                                    '2026-10-05 09:15:00'),
    ('TRX-2026-0002', '9988776655', '5544332211',  1500000.00, 2500.00, 'MOBILE_BANKING',   'SUCCESS', NULL,                                    '2026-10-06 10:30:00'),
    ('TRX-2026-0003', '1122334455', '5544332211', 30000000.00, 6500.00, 'INTERNET_BANKING', 'FAILED',  'Melebihi limit transfer harian',        '2026-10-07 13:45:00'),
    ('TRX-2026-0004', '5544332211', '9988776655', 25000000.00, 2500.00, 'MOBILE_BANKING',   'FAILED',  'Saldo tidak mencukupi',                 '2026-10-08 08:20:00'),
    ('TRX-2026-0005', '9988776655', '1122334455',   750000.00,    0.00, 'ATM',              'SUCCESS', NULL,                                    '2026-10-09 16:05:00'),
    ('TRX-2025-0099', '5544332211', '1122334455', 40000000.00, 6500.00, 'INTERNET_BANKING', 'FAILED',  'Melebihi limit transfer per transaksi', '2025-12-20 11:00:00')
ON CONFLICT (reference_number) DO NOTHING;
