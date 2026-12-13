package com.juaracoding.banking.db;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Automation test lanjutan (Modul 11 Sesi 1-6):
 * - Perlindungan Silent Data Truncation (VARCHAR boundary)
 * - Validasi NOT NULL, admin_fee >= 0, status PENDING, dan nilai DEFAULT
 * - Pengujian DML UPDATE & DELETE rollback-safe dengan WHERE spesifik
 * - Audit trail JOIN lintas tabel (customers -> accounts -> transactions), paginasi, & filter tanggal
 * - Simulasi Idempotency / Double Deduction guard via reference_number UNIQUE
 */
class CoreBankingAdvancedQaTest {

    private static final String SQLSTATE_STRING_TRUNCATION = "22001";
    private static final String SQLSTATE_NOT_NULL_VIOLATION = "23502";
    private static final String SQLSTATE_UNIQUE_VIOLATION = "23505";
    private static final String SQLSTATE_CHECK_VIOLATION = "23514";

    @Test
    @DisplayName("Sesi 1: Database menolak string melebihi batas VARCHAR(n) alih-alih silent truncation")
    void shouldRejectOversizedStringsInsteadOfSilentTruncation() throws SQLException {
        String maxLengthsQuery = """
                SELECT table_name || '.' || column_name AS col_key, character_maximum_length
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND data_type = 'character varying'
                  AND table_name IN ('customers', 'accounts', 'transactions')
                """;

        Map<String, Integer> maxLengths = new HashMap<>();
        try (Connection conn = DatabaseTestSupport.openConnection(false);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(maxLengthsQuery)) {
            while (rs.next()) {
                maxLengths.put(rs.getString("col_key"), rs.getInt("character_maximum_length"));
            }

            assertEquals(16, maxLengths.get("customers.cif_number"));
            assertEquals(100, maxLengths.get("customers.full_name"));
            assertEquals(16, maxLengths.get("customers.id_card_number"));
            assertEquals(20, maxLengths.get("accounts.account_number"));
            assertEquals(3, maxLengths.get("accounts.currency"));
            assertEquals(30, maxLengths.get("transactions.reference_number"));

            try {
                String name101Chars = "A".repeat(101);
                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO customers (cif_number, full_name, email, phone_number, id_card_number) "
                                + "VALUES ('CIF-LEN-001', '" + name101Chars + "', 'len101@bank.com', '08120001111', '3171012345678881')",
                        SQLSTATE_STRING_TRUNCATION,
                        "full_name > 100 karakter"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO customers (cif_number, full_name, email, phone_number, id_card_number) "
                                + "VALUES ('CIF-2026-TOO-LONG-17', 'Test Panjang', 'len17@bank.com', '08120001112', '3171012345678882')",
                        SQLSTATE_STRING_TRUNCATION,
                        "cif_number > 16 karakter"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO accounts (account_number, customer_id, currency) "
                                + "VALUES ('9988001122', 1, 'IDRX')",
                        SQLSTATE_STRING_TRUNCATION,
                        "currency > 3 karakter"
                );
            } finally {
                conn.rollback();
            }
        }
    }

    @Test
    @DisplayName("Sesi 3 & 6: Validasi NOT NULL, admin_fee >= 0, status PENDING, dan nilai DEFAULT tabel")
    void shouldEnforceNotNullFeeNonNegativeAndDefaultValues() throws SQLException {
        try (Connection conn = DatabaseTestSupport.openConnection(false)) {
            try {
                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO customers (cif_number, full_name, email, phone_number, id_card_number) "
                                + "VALUES ('CIF-NULL-001', NULL, 'null1@bank.com', '08120001113', '3171012345678883')",
                        SQLSTATE_NOT_NULL_VIOLATION,
                        "customers.full_name NULL"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO accounts (account_number, customer_id) VALUES ('9988001123', NULL)",
                        SQLSTATE_NOT_NULL_VIOLATION,
                        "accounts.customer_id NULL"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO transactions (reference_number, source_account, destination_account, amount, channel, status) "
                                + "VALUES ('TRX-NULL-001', '1122334455', '9988776655', NULL, 'ATM', 'PENDING')",
                        SQLSTATE_NOT_NULL_VIOLATION,
                        "transactions.amount NULL"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO transactions (reference_number, source_account, destination_account, amount, admin_fee, channel, status) "
                                + "VALUES ('TRX-FEE-NEG', '1122334455', '9988776655', 50000.00, -1000.00, 'ATM', 'SUCCESS')",
                        SQLSTATE_CHECK_VIOLATION,
                        "transactions.admin_fee negatif"
                );

                // Verifikasi DEFAULT columns bekerja saat nilai opsional tidak diisi
                try (Statement stmt = conn.createStatement()) {
                    stmt.executeUpdate(
                            "INSERT INTO customers (cif_number, full_name, email, phone_number, id_card_number) "
                                    + "VALUES ('CIF-DEF-001', 'Default Test', 'default.test@bank.com', '08120001114', '3171012345678884')"
                    );
                    try (ResultSet rs = stmt.executeQuery(
                            "SELECT customer_id, status, created_at FROM customers WHERE cif_number = 'CIF-DEF-001'")) {
                        assertTrue(rs.next());
                        long newCustId = rs.getLong("customer_id");
                        assertEquals("ACTIVE", rs.getString("status"));
                        assertNotNull(rs.getTimestamp("created_at"));

                        stmt.executeUpdate(
                                "INSERT INTO accounts (account_number, customer_id) VALUES ('9988001124', " + newCustId + ")"
                        );
                    }
                    try (ResultSet rs = stmt.executeQuery(
                            "SELECT product_type, balance, currency, status, created_at FROM accounts WHERE account_number = '9988001124'")) {
                        assertTrue(rs.next());
                        assertEquals("SAVINGS", rs.getString("product_type"));
                        assertEquals(0, BigDecimal.ZERO.compareTo(rs.getBigDecimal("balance")));
                        assertEquals("IDR", rs.getString("currency"));
                        assertEquals("ACTIVE", rs.getString("status"));
                        assertNotNull(rs.getTimestamp("created_at"));
                    }

                    // Verifikasi status PENDING dan default admin_fee = 0.00 diterima
                    stmt.executeUpdate(
                            "INSERT INTO transactions (reference_number, source_account, destination_account, amount, channel, status) "
                                    + "VALUES ('TRX-PEND-001', '1122334455', '9988776655', 125000.00, 'INTERNET_BANKING', 'PENDING')"
                    );
                    try (ResultSet rs = stmt.executeQuery(
                            "SELECT admin_fee, status FROM transactions WHERE reference_number = 'TRX-PEND-001'")) {
                        assertTrue(rs.next());
                        assertEquals(0, BigDecimal.ZERO.compareTo(rs.getBigDecimal("admin_fee")));
                        assertEquals("PENDING", rs.getString("status"));
                    }
                }
            } finally {
                conn.rollback();
            }
        }
    }

    @Test
    @DisplayName("Sesi 4: DML UPDATE dan DELETE dengan WHERE spesifik mengubah tepat 1 baris (rollback-safe)")
    void shouldUpdateAndDeleteTargetedRowsSafelyWithinTransaction() throws SQLException {
        try (Connection conn = DatabaseTestSupport.openConnection(false)) {
            try (Statement stmt = conn.createStatement()) {
                // Re-aktivasi nasabah terblokir CIF-2026-004 hanya mengenai 1 baris
                int updatedCust = stmt.executeUpdate(
                        "UPDATE customers SET status = 'ACTIVE' WHERE cif_number = 'CIF-2026-004'");
                assertEquals(1, updatedCust);

                // Debet saldo 1122334455 sebesar Rp 5.000.000 hanya mengenai 1 baris
                int updatedAcc = stmt.executeUpdate(
                        "UPDATE accounts SET balance = balance - 5000000.00 WHERE account_number = '1122334455'");
                assertEquals(1, updatedAcc);

                try (ResultSet rs = stmt.executeQuery(
                        "SELECT balance FROM accounts WHERE account_number = '1122334455'")) {
                    assertTrue(rs.next());
                    assertEquals(0, new BigDecimal("45000000.00").compareTo(rs.getBigDecimal("balance")));
                }

                // Update ke saldo negatif tetap harus ditolak CHECK constraint
                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "UPDATE accounts SET balance = -1.00 WHERE account_number = '1122334455'",
                        SQLSTATE_CHECK_VIOLATION,
                        "UPDATE saldo menjadi negatif"
                );

                // Simulasi cleanup DELETE dummy record
                stmt.executeUpdate(
                        "INSERT INTO accounts (account_number, customer_id, product_type, balance, currency, status) "
                                + "VALUES ('9999999999', 1, 'SAVINGS', 100000.00, 'IDR', 'ACTIVE')");
                int deleted = stmt.executeUpdate("DELETE FROM accounts WHERE account_number = '9999999999'");
                assertEquals(1, deleted);
            } finally {
                conn.rollback();
            }
        }
    }

    @Test
    @DisplayName("Sesi 5 & 6: Audit trail JOIN lintas tabel, paginasi OFFSET, rentang tanggal, dan mata uang IDR")
    void shouldVerifyCrossTableAuditJoinPaginationAndDateRangeQueries() throws SQLException {
        try (Connection conn = DatabaseTestSupport.openConnection(true);
             Statement stmt = conn.createStatement()) {

            // Pastikan seluruh transaksi punya rekening sumber & tujuan valid hingga ke customer
            String auditJoinSql = """
                    SELECT t.reference_number,
                           cs.full_name AS sender_name,
                           cd.full_name AS receiver_name,
                           t.amount,
                           t.status
                    FROM transactions t
                    JOIN accounts sa ON sa.account_number = t.source_account
                    JOIN customers cs ON cs.customer_id = sa.customer_id
                    JOIN accounts da ON da.account_number = t.destination_account
                    JOIN customers cd ON cd.customer_id = da.customer_id
                    ORDER BY t.transaction_id
                    """;
            int joinedRows = 0;
            try (ResultSet rs = stmt.executeQuery(auditJoinSql)) {
                while (rs.next()) {
                    assertNotNull(rs.getString("sender_name"));
                    assertNotNull(rs.getString("receiver_name"));
                    joinedRows++;
                }
            }
            assertEquals(6, joinedRows, "Semua 6 transaksi harus terhubung utuh ke akun dan nasabah");

            // Sesi 5: NOT IN ('IDR') harus kosong (semua rekening IDR)
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT COUNT(*) FROM accounts WHERE currency NOT IN ('IDR')")) {
                assertTrue(rs.next());
                assertEquals(0, rs.getInt(1));
            }

            // Sesi 5: Paginasi halaman kedua (LIMIT 2 OFFSET 2) mengembalikan nasabah ke-3 dan ke-4
            List<String> page2Cifs = new ArrayList<>();
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT cif_number FROM customers ORDER BY customer_id ASC LIMIT 2 OFFSET 2")) {
                while (rs.next()) {
                    page2Cifs.add(rs.getString("cif_number"));
                }
            }
            assertEquals(List.of("CIF-2026-003", "CIF-2026-004"), page2Cifs);

            // Sesi 5: Rentang tanggal 2026-10-01 s/d 2026-10-15 mengembalikan 5 transaksi Oktober 2026
            List<String> octRefs = new ArrayList<>();
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT reference_number FROM transactions "
                            + "WHERE created_at BETWEEN '2026-10-01 00:00:00' AND '2026-10-15 23:59:59' "
                            + "ORDER BY reference_number")) {
                while (rs.next()) {
                    octRefs.add(rs.getString("reference_number"));
                }
            }
            assertEquals(5, octRefs.size());
        }
    }

    @Test
    @DisplayName("Sesi 1: Idempotency key (reference_number UNIQUE) mencegah double deduction transaksi")
    void shouldPreventDoubleDeductionViaUniqueReferenceNumber() throws SQLException {
        BigDecimal transferAmount = new BigDecimal("1000000.00");

        try (Connection conn = DatabaseTestSupport.openConnection(false)) {
            try {
                // Eksekusi pertama dengan reference_number unik berhasil & memotong saldo 1x
                try (PreparedStatement debit = conn.prepareStatement(
                        "UPDATE accounts SET balance = balance - ? WHERE account_number = ? AND balance >= ?");
                     PreparedStatement insertTrx = conn.prepareStatement(
                             "INSERT INTO transactions (reference_number, source_account, destination_account, amount, admin_fee, channel, status) "
                                     + "VALUES (?, '1122334455', '9988776655', ?, 2500.00, 'MOBILE_BANKING', 'SUCCESS')")) {
                    debit.setBigDecimal(1, transferAmount);
                    debit.setString(2, "1122334455");
                    debit.setBigDecimal(3, transferAmount);
                    assertEquals(1, debit.executeUpdate());

                    insertTrx.setString(1, "TRX-IDEMP-2026-01");
                    insertTrx.setBigDecimal(2, transferAmount);
                    assertEquals(1, insertTrx.executeUpdate());
                }

                // Percobaan ulang (retry / double click) dengan reference_number sama wajib gagal
                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO transactions (reference_number, source_account, destination_account, amount, admin_fee, channel, status) "
                                + "VALUES ('TRX-IDEMP-2026-01', '1122334455', '9988776655', 1000000.00, 2500.00, 'MOBILE_BANKING', 'SUCCESS')",
                        SQLSTATE_UNIQUE_VIOLATION,
                        "Retry transaksi dengan idempotency key (reference_number) duplikat"
                );
            } finally {
                conn.rollback();
            }
        }
    }
}
