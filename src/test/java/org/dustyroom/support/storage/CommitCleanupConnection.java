package org.dustyroom.support.storage;

import org.apache.commons.lang3.function.FailableConsumer;
import org.sqlite.jdbc4.JDBC4Connection;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Commit to the real SQLite file, then fail only the return to auto-commit. */
public final class CommitCleanupConnection extends JDBC4Connection {
    private final SQLException failure = new SQLException("Cannot restore auto-commit");
    private boolean committed;

    private CommitCleanupConnection(Path database) throws SQLException {
        super("jdbc:sqlite:" + database, database.toString(), new Properties());
    }

    public static SQLException failAfterCommit(Path database, FailableConsumer<Connection, SQLException> operation)
            throws SQLException {
        try (CommitCleanupConnection connection = new CommitCleanupConnection(database)) {
            SQLException thrown = assertThrows(SQLException.class, () -> operation.accept(connection));
            assertSame(connection.failure, thrown);
            assertTrue(connection.isClosed());
            return thrown;
        }
    }

    @Override
    public void commit() throws SQLException {
        super.commit();
        committed = true;
    }

    @Override
    public void setAutoCommit(boolean autoCommit) throws SQLException {
        if (autoCommit && committed) {
            throw failure;
        }
        super.setAutoCommit(autoCommit);
    }
}
