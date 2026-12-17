package org.dustyroom.be.utils;

import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.function.FailableBooleanSupplier;
import org.apache.commons.lang3.function.FailableRunnable;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Savepoint;

import static org.dustyroom.be.utils.TransactionOutcome.COMMITTED;
import static org.dustyroom.be.utils.TransactionOutcome.ROLLED_BACK;
import static org.dustyroom.be.utils.TransactionOutcome.UNKNOWN;

@UtilityClass
public class SqliteUtils {
    public static Connection connect(Path database) throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + database);
    }

    /** Open a profile only if it still exists. Never silently replace a disconnected database. */
    public static Connection reconnect(Path database) throws SQLException {
        if (!Files.isRegularFile(database, LinkOption.NOFOLLOW_LINKS)) {
            throw new SQLException("Reader profile unavailable");
        }
        return DriverManager.getConnection("jdbc:sqlite:" + database.toUri().toASCIIString() + "?mode=rw");
    }

    public static void inTransaction(Connection connection, FailableRunnable<SQLException> operation) throws SQLException {
        commitIf(connection, () -> {
            operation.run();
            return true;
        });
    }

    /** Run file cleanup exactly once after a known commit, including when restoring auto-commit fails. */
    public static void inTransaction(Connection connection, FailableRunnable<SQLException> operation,
                                     FailableRunnable<SQLException> afterCommit) throws SQLException {
        try {
            inTransaction(connection, operation);
        } catch (TransactionFailure failure) {
            if (failure.getOutcome() == COMMITTED) {
                runSuppressed(afterCommit, failure);
            }
            throw failure;
        }
        try {
            afterCommit.run();
        } catch (SQLException | RuntimeException failure) {
            throw new TransactionFailure(COMMITTED, failure);
        }
    }

    /** Returning false declines the write without throwing a synthetic SQL error. */
    public static TransactionOutcome commitIf(Connection connection, FailableBooleanSupplier<SQLException> operation)
            throws SQLException {
        if (!connection.getAutoCommit()) {
            throw new SQLException("Connection already has an active transaction");
        }
        try {
            connection.setAutoCommit(false);
        } catch (SQLException | RuntimeException failure) {
            // Xerial changes its JDBC flag before SQLite accepts BEGIN.
            runSuppressed(connection::close, failure);
            throw new TransactionFailure(ROLLED_BACK, failure);
        }

        Savepoint original;
        boolean accepted;
        try {
            original = connection.setSavepoint();
            accepted = operation.getAsBoolean();
        } catch (SQLException failure) {
            runSuppressed(() -> rollback(connection), failure);
            throw new TransactionFailure(ROLLED_BACK, failure);
        } catch (RuntimeException | Error failure) {
            runSuppressed(() -> rollback(connection), failure);
            throw failure;
        }
        if (!accepted) {
            rollback(connection);
            return ROLLED_BACK;
        }

        try {
            connection.commit();
        } catch (SQLException | RuntimeException failure) {
            // Xerial executes COMMIT and then BEGIN. A plain rollback can succeed on the next
            // transaction. Only the original savepoint proves that our changes can still be undone.
            try {
                connection.rollback(original);
            } catch (SQLException | RuntimeException uncertain) {
                failure.addSuppressed(uncertain);
                runSuppressed(connection::close, failure);
                throw new TransactionFailure(UNKNOWN, failure);
            }
            runSuppressed(() -> rollback(connection), failure);
            throw new TransactionFailure(ROLLED_BACK, failure);
        }

        try {
            connection.setAutoCommit(true);
        } catch (SQLException | RuntimeException failure) {
            runSuppressed(connection::close, failure);
            throw new TransactionFailure(COMMITTED, failure);
        }
        return COMMITTED;
    }

    private static void rollback(Connection connection) throws SQLException {
        try {
            connection.rollback();
            connection.setAutoCommit(true);
        } catch (SQLException | RuntimeException failure) {
            runSuppressed(connection::close, failure);
            throw new TransactionFailure(ROLLED_BACK, failure);
        }
    }

    private static void runSuppressed(FailableRunnable<? extends Exception> action, Throwable failure) {
        try {
            action.run();
        } catch (Exception | Error cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
    }

    public static PreparedStatement prepare(Connection connection, String query, Object... values) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(query);
        try {
            bind(statement, values);
            return statement;
        } catch (SQLException | RuntimeException failure) {
            try {
                statement.close();
            } catch (SQLException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    public static int update(Connection connection, String query, Object... values) throws SQLException {
        try (PreparedStatement statement = prepare(connection, query, values)) {
            return statement.executeUpdate();
        }
    }

    public static void addBatch(PreparedStatement statement, Object... values) throws SQLException {
        bind(statement, values);
        statement.addBatch();
    }

    /** Bind every parameter on each reuse so an incomplete row cannot inherit stale values. */
    public static void bind(PreparedStatement statement, Object... values) throws SQLException {
        int expected = statement.getParameterMetaData().getParameterCount();
        if (values.length != expected) {
            throw new SQLException("Expected " + expected + " SQL parameters, received " + values.length);
        }

        for (int index = 0; index < values.length; index++) {
            statement.setObject(index + 1, values[index]);
        }
    }
}
