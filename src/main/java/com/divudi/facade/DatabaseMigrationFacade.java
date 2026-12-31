package com.divudi.facade;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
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
 * Schema (DDL) access to hmisPU for the Update Database button.
 */
@Stateless
public class DatabaseMigrationFacade {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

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

    private Connection getRawJdbcConnection() throws Exception {
        EntityManagerImpl emImpl = em.unwrap(EntityManagerImpl.class);
        ServerSession serverSession = emImpl.getServerSession();
        DataSource ds = ((JNDIConnector) serverSession.getLogin().getConnector()).getDataSource();
        return ds.getConnection();
    }
}
