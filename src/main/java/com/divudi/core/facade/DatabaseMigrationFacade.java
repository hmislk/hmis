/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.facade;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.sql.DataSource;
import org.eclipse.persistence.internal.jpa.EntityManagerImpl;
import org.eclipse.persistence.sessions.JNDIConnector;
import org.eclipse.persistence.sessions.server.ServerSession;

/**
 * Native DDL operations on the main database
 *
 * @author Dr M H B Ariyaratne <buddhika.ari@gmail.com>
 */
@Stateless
public class DatabaseMigrationFacade {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    /**
     * Execute a DDL statement (CREATE TABLE, ALTER TABLE, SET, etc.) outside JTA.
     *
     * DDL statements cause MySQL to issue an implicit COMMIT, which
     * desynchronises the JTA transaction manager and causes "Transaction
     * aborted". This method obtains a raw JDBC connection directly from
     * EclipseLink's datasource — bypassing JTA entirely — and sets
     * autoCommit=true so MySQL's implicit commits are harmless.
     *
     * Must NOT be called inside an active JTA transaction; the
     * NOT_SUPPORTED attribute suspends any surrounding transaction.
     */
    /**
     * True when the table already has a primary key (one query on INFORMATION_SCHEMA).
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public boolean tableHasPrimaryKey(String tableName) throws Exception {
        Connection conn = getRawJdbcConnection();
        try {
            try (java.sql.PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS "
                    + "WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = UPPER(?) "
                    + "AND CONSTRAINT_TYPE = 'PRIMARY KEY'")) {
                ps.setString(1, tableName);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() && rs.getLong(1) > 0;
                }
            }
        } finally {
            conn.close();
        }
    }

    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void executeDdlNative(String sql) throws Exception {
        if (sql == null || sql.trim().isEmpty()) {
            throw new IllegalArgumentException("SQL statement cannot be null or empty");
        }
        Connection conn = getRawJdbcConnection();
        try {
            conn.setAutoCommit(true);
            try (Statement stmt = conn.createStatement()) {
                stmt.execute(sql);
            }
        } finally {
            // Restore autoCommit=false before returning connection to Payara's JTA pool.
            // Without this, the pool hands the connection (with autoCommit=true) to the
            // next JTA operation, which breaks JTA enlistment and causes
            // java.lang.reflect.UndeclaredThrowableException wrapped in SQLException.
            try { conn.setAutoCommit(false); } catch (Exception ignored) { }
            conn.close();
        }
    }

    private static final Logger LOGGER = Logger.getLogger(DatabaseMigrationFacade.class.getName());

    /**
     * Obtain a raw JDBC connection from EclipseLink's JNDI datasource,
     * completely outside JTA. Caller is responsible for closing it.
     */
    private Connection getRawJdbcConnection() throws Exception {
        EntityManagerImpl emImpl = em.unwrap(EntityManagerImpl.class);
        ServerSession serverSession = emImpl.getServerSession();
        DataSource ds = ((JNDIConnector) serverSession.getLogin().getConnector()).getDataSource();
        return ds.getConnection();
    }

    /**
     * Scan every table in the current schema for a BIGINT ID primary key that
     * lacks AUTO_INCREMENT and apply it, preserving each column's exact type.
     * Runs outside JTA so DDL implicit COMMITs cannot desync the transaction
     * manager. Relaxes sql_mode for the duration of the rebuild so a table
     * whose OTHER columns carry legacy invalid defaults (e.g. TIMESTAMP
     * DEFAULT '0000-00-00 00:00:00') does not fail with error 1067 when
     * MODIFY COLUMN re-validates every column.
     *
     * Safe to call at every startup: tables that already have AUTO_INCREMENT
     * are skipped by the information_schema query. FK checks are disabled for
     * the duration so child-table ALTER statements do not fail.
     *
     * @return list of table names that were altered (empty when nothing needed)
     * @throws Exception (specifically SQLException) if any detected table still
     *         lacks AUTO_INCREMENT after the fix loop (e.g. lock timeout or
     *         missing privilege) — callers must not treat a silent partial
     *         failure as success.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public List<String> applyAutoIncrementToAllEntityTables() throws Exception {
        List<String> altered = new ArrayList<>();
        Connection conn = getRawJdbcConnection();
        try {
            conn.setAutoCommit(true);
            String detectQuery = "SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE FROM INFORMATION_SCHEMA.COLUMNS "
                    + "WHERE TABLE_SCHEMA = DATABASE() "
                    + "AND UPPER(COLUMN_NAME) = 'ID' "
                    + "AND COLUMN_KEY = 'PRI' "
                    + "AND DATA_TYPE = 'bigint' "
                    + "AND EXTRA NOT LIKE '%auto_increment%' "
                    + "ORDER BY TABLE_NAME";

            List<String[]> rows = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(detectQuery);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new String[]{rs.getString(1), rs.getString(2), rs.getString(3)});
                }
            }
            if (rows.isEmpty()) {
                return altered;
            }

            String originalSqlMode;
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT @@SESSION.sql_mode")) {
                originalSqlMode = rs.next() ? rs.getString(1) : "";
            }
            try (Statement relaxMode = conn.createStatement()) {
                relaxMode.execute("SET SESSION sql_mode = ''");
            }
            try (Statement fkOff = conn.createStatement()) {
                fkOff.execute("SET FOREIGN_KEY_CHECKS=0");
            }
            try {
                for (String[] row : rows) {
                    String tableName = row[0];
                    String columnName = row[1];
                    String columnType = row[2];
                    try (Statement stmt = conn.createStatement()) {
                        stmt.execute("ALTER TABLE `" + tableName + "` MODIFY COLUMN `" + columnName
                                + "` " + columnType + " NOT NULL AUTO_INCREMENT");
                        altered.add(tableName);
                        LOGGER.info("AutoIncrement: applied to table `" + tableName + "`");
                    } catch (Exception e) {
                        LOGGER.log(Level.WARNING, "AutoIncrement: could not alter `" + tableName + "` — skipping", e);
                    }
                }
            } finally {
                try (Statement fkOn = conn.createStatement()) {
                    fkOn.execute("SET FOREIGN_KEY_CHECKS=1");
                }
                try (PreparedStatement restoreMode = conn.prepareStatement("SET SESSION sql_mode = ?")) {
                    restoreMode.setString(1, originalSqlMode);
                    restoreMode.execute();
                }
            }

            List<String> remaining = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(detectQuery);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    remaining.add(rs.getString(1));
                }
            }
            if (!remaining.isEmpty()) {
                throw new java.sql.SQLException("AUTO_INCREMENT could not be applied to: " + String.join(", ", remaining));
            }
        } finally {
            // Restore autoCommit=false before returning connection to Payara's JTA pool.
            // Without this, the pool hands the connection (with autoCommit=true) to the
            // next JTA operation, which breaks JTA enlistment and causes
            // java.lang.reflect.UndeclaredThrowableException wrapped in SQLException.
            try { conn.setAutoCommit(false); } catch (Exception ignored) { }
            conn.close();
        }
        return altered;
    }
}
