# Ujian Minggu ke-2 — Core Banking Fraud & Audit Trail Database Testing

Repository tugas **Modul 11: Dasar Relational Database (RDBMS) & SQL DDL/DML untuk Database Testing** (Bootcamp SQA Automation Engineer — JuaraCoding), dilengkapi **Database Query Automation Testing** menggunakan **Java 21 + Maven + JUnit 5 + PostgreSQL JDBC**.

## Struktur Project

```text
.
├── 01_schema_ddl.sql              # Skrip DDL tabel customers, accounts, transactions + constraints
├── 02_seed_data_dml.sql           # Skrip DML seeding 4 nasabah, 4 rekening, 6 riwayat transaksi
├── 03_qa_validation_queries.sql   # 5 Query Investigasi QA (BETWEEN, AND, ILIKE/OR, ORDER BY/LIMIT, LIKE)
├── pom.xml                        # Konfigurasi Maven, JUnit 5, dan PostgreSQL JDBC Driver
└── src/test/java/com/juaracoding/banking/db/
    ├── DatabaseTestSupport.java             # Helper koneksi JDBC, SQL loader, dan SAVEPOINT rollback
    ├── CoreBankingSchemaConstraintTest.java # Verifikasi skema, tipe NUMERIC, negative test constraints, simulasi DML
    ├── CoreBankingQaQueriesTest.java        # Eksekusi & assertion otomatis 5 query dari 03_qa_validation_queries.sql
    └── CoreBankingAdvancedQaTest.java       # Pengujian lanjutan Sesi 1-6 (truncation, NOT NULL, UPDATE/DELETE, JOIN, idempotency)
```

## Cakupan Pengujian Otomatis

1. **`CoreBankingSchemaConstraintTest`**
   - Memverifikasi keberadaan tabel `customers`, `accounts`, `transactions` dan memastikan kolom nominal uang (`balance`, `amount`, `admin_fee`) bertipe `NUMERIC` (bukan `FLOAT`/`DOUBLE`).
   - Memverifikasi ketersediaan baseline data seed (`>= 4` customers, `>= 4` accounts, `>= 6` transactions).
   - **Negative Testing (Rollback-Safe dengan `SAVEPOINT`)**:
     - `CHECK` constraint: menolak status customer tidak valid, saldo negatif (simulasi frontend validation bypass), status rekening tidak valid, nominal transfer `<= 0`, rekening asal = tujuan, dan channel transaksi tidak valid (`SQLState 23514`).
     - `UNIQUE` & `FOREIGN KEY` constraint: menolak duplikat `cif_number`, duplikat `reference_number`, dan referensi `customer_id`/`account_number` yang tidak ada (`SQLState 23505` / `23503`).
   - Simulasi atomik transfer (`UPDATE accounts` + `INSERT transactions`) dengan verifikasi presisi `BigDecimal` dan `ROLLBACK` agar data database tidak berubah.

2. **`CoreBankingQaQueriesTest`**
   - Membaca langsung ke-5 query dari `03_qa_validation_queries.sql` dan memverifikasi hasil terhadap `core_banking_db`:
     - **Query 1**: Rekening `ACTIVE` dengan saldo `Rp 1.000.000`–`Rp 20.000.000` terurut `DESC`.
     - **Query 2**: Transaksi channel `MOBILE_BANKING` berstatus `SUCCESS`.
     - **Query 3**: Pencarian nasabah `Aminah` atau `Hermawan` secara *case-insensitive* (`ILIKE`).
     - **Query 4**: 2 transaksi dengan nominal terbesar (`ORDER BY amount DESC LIMIT 2`).
     - **Query 5**: Transaksi `FAILED` beserta `failure_reason` dengan awalan `TRX-2026` (`LIKE`).

3. **`CoreBankingAdvancedQaTest`**
   - **Silent Data Truncation Guard**: Memverifikasi batas `VARCHAR(n)` pada metadata dan memastikan input melebihi batas ditolak dengan `SQLState 22001`.
   - **Constraints & Defaults**: Negative test `NOT NULL` (`SQLState 23502`), `admin_fee < 0` (`SQLState 23514`), status `PENDING`, serta verifikasi nilai `DEFAULT`.
   - **DML `UPDATE` & `DELETE` Rollback-Safe**: Memastikan `UPDATE`/`DELETE` dengan `WHERE` spesifik hanya memengaruhi 1 baris dan perubahan saldo negatif ditolak.
   - **Audit Trail & Query Lanjutan**: Validasi `JOIN` lintas 3 tabel (`customers` → `accounts` → `transactions`), paginasi `LIMIT/OFFSET`, filter rentang tanggal `BETWEEN`, dan `NOT IN ('IDR')`.
   - **Idempotency / Double Deduction Guard**: Memverifikasi `reference_number UNIQUE` menolak retry transaksi duplikat (`SQLState 23505`).

## Cara Menjalankan Automation Test

Pastikan PostgreSQL database `core_banking_db` sudah berjalan dengan skema dan data dari `01_schema_ddl.sql` dan `02_seed_data_dml.sql`.

```bash
mvn test
```

Konfigurasi koneksi default (`localhost:5435`, database `core_banking_db`, user `jc_sqa`) dapat diubah melalui system property atau environment variable:

```bash
mvn test -Ddb.url=jdbc:postgresql://localhost:5435/core_banking_db -Ddb.user=jc_sqa -Ddb.password=YOUR_PASSWORD
```
