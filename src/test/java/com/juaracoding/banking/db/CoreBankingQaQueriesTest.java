package com.juaracoding.banking.db;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Automation test untuk menjalankan dan memverifikasi seluruh 5 Query Investigasi QA
 * langsung dari file 03_qa_validation_queries.sql terhadap database core_banking_db.
 */
class CoreBankingQaQueriesTest {

    private static List<String> qaQueries;

    @BeforeAll
    static void loadQueriesFromFile() throws IOException {
        qaQueries = DatabaseTestSupport.loadSqlStatements("03_qa_validation_queries.sql");
        assertEquals(5, qaQueries.size(), "03_qa_validation_queries.sql harus berisi tepat 5 query investigasi QA");
    }

    @Test
    @DisplayName("Query 1: Rekening ACTIVE dengan saldo Rp 1.000.000 - Rp 20.000.000 terurut DESC")
    void shouldReturnActiveAccountsBetweenOneAndTwentyMillionSortedDesc() throws SQLException {
        List<String> accounts = new ArrayList<>();
        List<BigDecimal> balances = new ArrayList<>();

        try (Connection conn = DatabaseTestSupport.openConnection(true);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(qaQueries.get(0))) {
            while (rs.next()) {
                assertEquals("ACTIVE", rs.getString("status"));
                BigDecimal balance = rs.getBigDecimal("balance");
                assertTrue(balance.compareTo(new BigDecimal("1000000.00")) >= 0);
                assertTrue(balance.compareTo(new BigDecimal("20000000.00")) <= 0);
                accounts.add(rs.getString("account_number"));
                balances.add(balance);
            }
        }

        assertEquals(List.of("9988776655", "5544332211"), accounts);
        assertTrue(balances.get(0).compareTo(balances.get(1)) >= 0, "Urutan saldo harus DESC");
    }

    @Test
    @DisplayName("Query 2: Transaksi channel MOBILE_BANKING dengan status SUCCESS")
    void shouldReturnSuccessfulMobileBankingTransactions() throws SQLException {
        List<String> references = new ArrayList<>();

        try (Connection conn = DatabaseTestSupport.openConnection(true);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(qaQueries.get(1))) {
            while (rs.next()) {
                assertEquals("MOBILE_BANKING", rs.getString("channel"));
                assertEquals("SUCCESS", rs.getString("status"));
                references.add(rs.getString("reference_number"));
            }
        }

        assertEquals(List.of("TRX-2026-0001", "TRX-2026-0002"), references);
    }

    @Test
    @DisplayName("Query 3: Nasabah dengan nama mengandung 'Aminah' atau 'Hermawan' (case-insensitive ILIKE)")
    void shouldFindCustomersMatchingAminahOrHermawanCaseInsensitively() throws SQLException {
        List<String> customerNames = new ArrayList<>();

        try (Connection conn = DatabaseTestSupport.openConnection(true);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(qaQueries.get(2))) {
            while (rs.next()) {
                String name = rs.getString("full_name");
                String lower = name.toLowerCase();
                assertTrue(lower.contains("aminah") || lower.contains("hermawan"));
                customerNames.add(name);
            }
        }

        assertEquals(List.of("Siti Aminah", "Rudi Hermawan"), customerNames);
    }

    @Test
    @DisplayName("Query 4: 2 transaksi dengan nilai transfer terbesar (ORDER BY amount DESC LIMIT 2)")
    void shouldReturnTopTwoLargestTransactions() throws SQLException {
        List<String> references = new ArrayList<>();
        List<BigDecimal> amounts = new ArrayList<>();

        try (Connection conn = DatabaseTestSupport.openConnection(true);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(qaQueries.get(3))) {
            while (rs.next()) {
                references.add(rs.getString("reference_number"));
                amounts.add(rs.getBigDecimal("amount"));
            }
        }

        assertEquals(2, references.size());
        assertEquals(List.of("TRX-2025-0099", "TRX-2026-0003"), references);
        assertEquals(0, new BigDecimal("40000000.00").compareTo(amounts.get(0)));
        assertEquals(0, new BigDecimal("30000000.00").compareTo(amounts.get(1)));
    }

    @Test
    @DisplayName("Query 5: Transaksi FAILED beserta failure_reason dengan prefix 'TRX-2026'")
    void shouldReturnFailedTransactionsWithTrx2026PrefixAndFailureReason() throws SQLException {
        List<String> references = new ArrayList<>();
        List<String> reasons = new ArrayList<>();

        try (Connection conn = DatabaseTestSupport.openConnection(true);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(qaQueries.get(4))) {
            while (rs.next()) {
                String ref = rs.getString("reference_number");
                String reason = rs.getString("failure_reason");
                assertEquals("FAILED", rs.getString("status"));
                assertTrue(ref.startsWith("TRX-2026"));
                assertNotNull(reason);
                assertFalse(reason.isBlank());
                references.add(ref);
                reasons.add(reason);
            }
        }

        assertEquals(List.of("TRX-2026-0003", "TRX-2026-0004"), references);
        assertEquals(List.of("Melebihi limit transfer harian", "Saldo tidak mencukupi"), reasons);
    }
}
