package org.dustyroom.support.storage;

import org.apache.commons.lang3.function.FailableConsumer;
import org.dustyroom.be.utils.TransactionFailure;
import org.sqlite.jdbc4.JDBC4Connection;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Break one JDBC phase while leaving the real SQLite transaction and file intact. */
public final class FailingConnection extends JDBC4Connection {
    private final SQLException failure = new SQLException("Injected JDBC failure");
    private JdbcFault fault;
    private boolean committed;

    FailingConnection(Path database) throws SQLException {
        super("jdbc:sqlite:" + database, database.toString(), new Properties());
    }

    void failAt(JdbcFault fault) {
        this.fault = fault;
    }

    public static SQLException failTransaction(Path database, JdbcFault fault,
                                                FailableConsumer<Connection, SQLException> operation) throws SQLException {
        try (FailingConnection connection = new FailingConnection(database)) {
            connection.failAt(fault);
            TransactionFailure thrown = assertThrows(TransactionFailure.class, () -> operation.accept(connection));
            assertEquals(fault.getExpected(), thrown.getOutcome());
            assertSame(connection.failure, thrown.getCause());
            assertTrue(connection.isClosed());
            return thrown;
        }
    }

    @Override
    public void commit() throws SQLException {
        if (fault == JdbcFault.AFTER_ROLLBACK) {
            super.rollback();
            throw failure;
        }
        super.commit();
        if (fault == JdbcFault.AFTER_COMMIT) {
            throw failure;
        }
        committed = fault == JdbcFault.CLEANUP;
    }

    @Override
    public void close() throws SQLException {
        boolean fail = !isClosed() && fault == JdbcFault.CLOSE;
        super.close();
        if (fail) {
            throw failure;
        }
    }

    @Override
    public void setAutoCommit(boolean autoCommit) throws SQLException {
        if (autoCommit && committed) {
            throw failure;
        }
        super.setAutoCommit(autoCommit);
        if (!autoCommit && fault == JdbcFault.BEGIN) {
            throw failure;
        }
    }
}
