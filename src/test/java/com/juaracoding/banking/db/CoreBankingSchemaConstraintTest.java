package com.juaracoding.banking.db;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Automation test untuk memverifikasi integritas skema DDL, tipe data NUMERIC perbankan,
 * constraints (CHECK, UNIQUE, FOREIGN KEY), dan simulasi transaksi DML yang rollback-safe.
 */
class CoreBankingSchemaConstraintTest {

    private static final String SQLSTATE_CHECK_VIOLATION = "23514";
    private static final String SQLSTATE_UNIQUE_VIOLATION = "23505";
    private static final String SQLSTATE_FK_VIOLATION = "23503";

    @Test
    @DisplayName("Skema DDL memiliki tabel customers, accounts, transactions dan kolom uang bertipe NUMERIC")
    void shouldUseNumericForMoneyColumnsAndHaveCoreTables() throws SQLException {
        String query = """
                SELECT table_name, column_name, data_type, numeric_precision, numeric_scale
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name IN ('customers', 'accounts', 'transactions')
                """;

        Map<String, String> columnTypes = new HashMap<>();
        try (Connection conn = DatabaseTestSupport.openConnection(true);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            while (rs.next()) {
                String key = rs.getString("table_name") + "." + rs.getString("column_name");
                columnTypes.put(key, rs.getString("data_type"));
            }
        }

        assertTrue(columnTypes.containsKey("customers.customer_id"));
        assertTrue(columnTypes.containsKey("accounts.account_number"));
        assertTrue(columnTypes.containsKey("transactions.transaction_id"));

        // Sesuai aturan Modul 11: nilai uang wajib NUMERIC/DECIMAL, bukan FLOAT/DOUBLE
        assertEquals("numeric", columnTypes.get("accounts.balance"));
        assertEquals("numeric", columnTypes.get("transactions.amount"));
        assertEquals("numeric", columnTypes.get("transactions.admin_fee"));
    }

    @Test
    @DisplayName("Data seed awal Modul 11 tersedia (min. 4 customers, 4 accounts, 6 transactions)")
    void shouldContainMinimumSeededRecords() throws SQLException {
        try (Connection conn = DatabaseTestSupport.openConnection(true)) {
            assertTrue(countRows(conn, "customers") >= 4, "Jumlah customers minimal 4");
            assertTrue(countRows(conn, "accounts") >= 4, "Jumlah accounts minimal 4");
            assertTrue(countRows(conn, "transactions") >= 6, "Jumlah transactions minimal 6");
        }
    }

    @Test
    @DisplayName("Negative Test CHECK constraints menolak status invalid, saldo negatif, dan transaksi anomali")
    void shouldEnforceCheckConstraints() throws SQLException {
        try (Connection conn = DatabaseTestSupport.openConnection(false)) {
            try {
                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO customers (cif_number, full_name, email, phone_number, id_card_number, status) "
                                + "VALUES ('CIF-TEST-999', 'Test User', 'test999@bank.com', '08120000999', '3171012345679999', 'VIP')",
                        SQLSTATE_CHECK_VIOLATION,
                        "Status customer tidak valid (VIP)"
                );

                // Simulasi frontend validation bypass: saldo negatif harus ditolak database
                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO accounts (account_number, customer_id, product_type, balance, currency, status) "
                                + "VALUES ('9999000011', 1, 'SAVINGS', -500000.00, 'IDR', 'ACTIVE')",
                        SQLSTATE_CHECK_VIOLATION,
                        "Saldo rekening negatif"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO accounts (account_number, customer_id, product_type, balance, currency, status) "
                                + "VALUES ('9999000012', 1, 'SAVINGS', 100000.00, 'IDR', 'FROZEN')",
                        SQLSTATE_CHECK_VIOLATION,
                        "Status rekening tidak valid (FROZEN)"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO transactions (reference_number, source_account, destination_account, amount, channel, status) "
                                + "VALUES ('TRX-NEG-001', '1122334455', '9988776655', 0.00, 'MOBILE_BANKING', 'SUCCESS')",
                        SQLSTATE_CHECK_VIOLATION,
                        "Nominal transfer 0"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO transactions (reference_number, source_account, destination_account, amount, channel, status) "
                                + "VALUES ('TRX-NEG-002', '1122334455', '1122334455', 50000.00, 'MOBILE_BANKING', 'SUCCESS')",
                        SQLSTATE_CHECK_VIOLATION,
                        "Rekening sumber dan tujuan sama"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO transactions (reference_number, source_account, destination_account, amount, channel, status) "
                                + "VALUES ('TRX-NEG-003', '1122334455', '9988776655', 50000.00, 'TELLER', 'SUCCESS')",
                        SQLSTATE_CHECK_VIOLATION,
                        "Channel transaksi tidak valid (TELLER)"
                );
            } finally {
                conn.rollback();
            }
        }
    }

    @Test
    @DisplayName("Negative Test UNIQUE dan FOREIGN KEY menjaga integritas referensi nasabah dan rekening")
    void shouldEnforceUniqueAndForeignKeyConstraints() throws SQLException {
        try (Connection conn = DatabaseTestSupport.openConnection(false)) {
            try {
                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO customers (cif_number, full_name, email, phone_number, id_card_number, status) "
                                + "VALUES ('CIF-2026-001', 'Duplikat', 'unik999@bank.com', '08120000998', '3171012345679998', 'ACTIVE')",
                        SQLSTATE_UNIQUE_VIOLATION,
                        "Duplikat cif_number"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO transactions (reference_number, source_account, destination_account, amount, channel, status) "
                                + "VALUES ('TRX-2026-0001', '1122334455', '9988776655', 10000.00, 'ATM', 'SUCCESS')",
                        SQLSTATE_UNIQUE_VIOLATION,
                        "Duplikat reference_number transaksi"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO accounts (account_number, customer_id, product_type, balance, currency, status) "
                                + "VALUES ('9999000099', 999999, 'SAVINGS', 100000.00, 'IDR', 'ACTIVE')",
                        SQLSTATE_FK_VIOLATION,
                        "Foreign key customer_id tidak ditemukan"
                );

                DatabaseTestSupport.assertSqlFailure(
                        conn,
                        "INSERT INTO transactions (reference_number, source_account, destination_account, amount, channel, status) "
                                + "VALUES ('TRX-FK-001', '0000000000', '9988776655', 10000.00, 'ATM', 'SUCCESS')",
                        SQLSTATE_FK_VIOLATION,
                        "Foreign key source_account tidak ditemukan"
                );
            } finally {
                conn.rollback();
            }
        }
    }

    @Test
    @DisplayName("Simulasi DML transfer dan rollback menjaga akurasi saldo NUMERIC tanpa merusak data")
    void shouldVerifyAtomicTransferAndRollbackCleanly() throws SQLException {
        BigDecimal transferAmount = new BigDecimal("250000.00");
        BigDecimal initialSourceBalance;

        try (Connection conn = DatabaseTestSupport.openConnection(false)) {
            try {
                initialSourceBalance = getBalance(conn, "1122334455");

                try (PreparedStatement debitStmt = conn.prepareStatement(
                        "UPDATE accounts SET balance = balance - ? WHERE account_number = ?");
                     PreparedStatement creditStmt = conn.prepareStatement(
                        "UPDATE accounts SET balance = balance + ? WHERE account_number = ?");
                     PreparedStatement trxStmt = conn.prepareStatement(
                        "INSERT INTO transactions (reference_number, source_account, destination_account, amount, admin_fee, channel, status) "
                                + "VALUES ('TRX-AUTO-SIM-001', '1122334455', '9988776655', ?, 2500.00, 'MOBILE_BANKING', 'SUCCESS')")) {
                    debitStmt.setBigDecimal(1, transferAmount);
                    debitStmt.setString(2, "1122334455");
                    assertEquals(1, debitStmt.executeUpdate());

                    creditStmt.setBigDecimal(1, transferAmount);
                    creditStmt.setString(2, "9988776655");
                    assertEquals(1, creditStmt.executeUpdate());

                    trxStmt.setBigDecimal(1, transferAmount);
                    assertEquals(1, trxStmt.executeUpdate());
                }

                BigDecimal updatedBalance = getBalance(conn, "1122334455");
                assertEquals(0, initialSourceBalance.subtract(transferAmount).compareTo(updatedBalance));
            } finally {
                conn.rollback();
            }

            // Pastikan rollback mengembalikan saldo awal secara persis
            assertEquals(0, initialSourceBalance.compareTo(getBalance(conn, "1122334455")));
        }
    }

    private static int countRows(Connection conn, String tableName) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + tableName)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static BigDecimal getBalance(Connection conn, String accountNumber) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT balance FROM accounts WHERE account_number = ?")) {
            ps.setString(1, accountNumber);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Rekening " + accountNumber + " harus ada");
                return rs.getBigDecimal("balance");
            }
        }
    }
}
