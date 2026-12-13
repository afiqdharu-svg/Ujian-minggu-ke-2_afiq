package com.juaracoding.banking.db;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Helper konfigurasi koneksi PostgreSQL, pembaca file SQL, dan eksekusi negative test rollback-safe.
 */
public final class DatabaseTestSupport {

    private static final String DEFAULT_URL = "jdbc:postgresql://localhost:5435/core_banking_db";
    private static final String DEFAULT_USER = "jc_sqa";
    private static final String DEFAULT_PASSWORD = "Bandung2026";

    private DatabaseTestSupport() {
    }

    /** Membuka koneksi JDBC dengan konfigurasi dari system property, env var, atau default lokal. */
    public static Connection openConnection(boolean autoCommit) throws SQLException {
        String url = resolveConfig("db.url", "DB_URL", DEFAULT_URL);
        String user = resolveConfig("db.user", "DB_USER", DEFAULT_USER);
        String password = resolveConfig("db.password", "DB_PASSWORD", DEFAULT_PASSWORD);

        Connection conn = DriverManager.getConnection(url, user, password);
        conn.setAutoCommit(autoCommit);
        return conn;
    }

    /** Memuat daftar statement SQL dari file dengan menghapus komentar baris (--). */
    public static List<String> loadSqlStatements(String relativePath) throws IOException {
        String raw = Files.readString(Path.of(relativePath));
        String withoutComments = Arrays.stream(raw.split("\\R"))
                .filter(line -> !line.stripLeading().startsWith("--"))
                .collect(Collectors.joining("\n"));

        return Arrays.stream(withoutComments.split(";"))
                .map(String::trim)
                .filter(stmt -> !stmt.isEmpty())
                .toList();
    }

    /**
     * Menjalankan SQL negatif di dalam SAVEPOINT lalu rollback agar tidak mengubah data asli,
     * serta memverifikasi PostgreSQL SQLState yang diharapkan (mis. 23514 CHECK, 23505 UNIQUE, 23503 FK).
     */
    public static void assertSqlFailure(Connection conn, String sql, String expectedSqlState, String caseName)
            throws SQLException {
        Savepoint sp = conn.setSavepoint();
        try (Statement stmt = conn.createStatement()) {
            SQLException ex = assertThrows(
                    SQLException.class,
                    () -> stmt.executeUpdate(sql),
                    "Seharusnya gagal untuk kasus: " + caseName
            );
            assertEquals(expectedSqlState, ex.getSQLState(),
                    "SQLState tidak sesuai untuk kasus '" + caseName + "': " + ex.getMessage());
        } finally {
            conn.rollback(sp);
        }
    }

    private static String resolveConfig(String sysProp, String envVar, String fallback) {
        String propVal = System.getProperty(sysProp);
        if (propVal != null && !propVal.isBlank()) {
            return propVal;
        }
        String envVal = System.getenv(envVar);
        if (envVal != null && !envVal.isBlank()) {
            return envVal;
        }
        return fallback;
    }
}
