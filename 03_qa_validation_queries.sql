-- 03_qa_validation_queries.sql
-- Modul 11: Query Investigasi QA

-- Query 1: Tampilkan seluruh rekening aktif yang memiliki saldo antara Rp 1.000.000
-- dan Rp 20.000.000 diurutkan dari saldo tertinggi ke terendah (BETWEEN, ORDER BY).
SELECT account_number, customer_id, product_type, balance, currency, status
FROM accounts
WHERE status = 'ACTIVE'
  AND balance BETWEEN 1000000.00 AND 20000000.00
ORDER BY balance DESC;

-- Query 2: Tampilkan transaksi yang dilakukan melalui channel 'MOBILE_BANKING'
-- dengan status 'SUCCESS' (WHERE ... AND ...).
SELECT transaction_id, reference_number, source_account, destination_account, amount, admin_fee, channel, status, created_at
FROM transactions
WHERE channel = 'MOBILE_BANKING'
  AND status = 'SUCCESS';

-- Query 3: Temukan nasabah yang namanya mengandung kata 'Aminah' atau 'Hermawan'
-- tanpa memperhatikan huruf besar/kecil (ILIKE, OR).
SELECT customer_id, cif_number, full_name, email, phone_number, status
FROM customers
WHERE full_name ILIKE '%Aminah%'
   OR full_name ILIKE '%Hermawan%';

-- Query 4: Tampilkan 2 transaksi dengan nilai transfer terbesar (ORDER BY ... DESC LIMIT 2).
SELECT transaction_id, reference_number, source_account, destination_account, amount, channel, status, created_at
FROM transactions
ORDER BY amount DESC
LIMIT 2;

-- Query 5: Tampilkan transaksi gagal beserta alasannya yang nomor referensinya
-- diawali dengan 'TRX-2026' (LIKE).
SELECT transaction_id, reference_number, amount, channel, status, failure_reason, created_at
FROM transactions
WHERE status = 'FAILED'
  AND reference_number LIKE 'TRX-2026%';
