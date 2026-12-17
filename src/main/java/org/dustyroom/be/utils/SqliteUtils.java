package org.dustyroom.be.utils;

import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.function.FailableRunnable;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;

@UtilityClass
public class SqliteUtils {
    public static final FailableRunnable<SQLException> NO_ACTION = () -> {};

    public static Connection connect(Path database) throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + database);
    }

    public static void inTransaction(Connection connection, FailableRunnable<SQLException> operation) throws SQLException {
        inTransaction(connection, operation, NO_ACTION, NO_ACTION);
    }

    /**
     * Undo staged changes if starting, running or committing the transaction fails.
     * Once commit returns, run only the committed cleanup, even if restoring auto-commit fails.
     * Close an unusable connection and suppress secondary cleanup errors on the original failure.
     */
    public static void inTransaction(Connection connection, FailableRunnable<SQLException> operation,
                                     FailableRunnable<? extends Exception> onRollback,
                                     FailableRunnable<SQLException> afterCommit) throws SQLException {
        try {
            commit(connection, operation);
        } catch (SQLException | RuntimeException | Error failure) {
            runSuppressed(onRollback, failure);
            throw failure;
        }

        try {
            connection.setAutoCommit(true);
        } catch (SQLException | RuntimeException | Error failure) {
            runSuppressed(afterCommit, failure);
            runSuppressed(connection::close, failure);
            throw failure;
        }
        afterCommit.run();
    }

    private static void commit(Connection connection, FailableRunnable<SQLException> operation) throws SQLException {
        if (!connection.getAutoCommit()) {
            throw new SQLException("Connection already has an active transaction");
        }
        connection.setAutoCommit(false);
        try {
            operation.run();
            connection.commit();
        } catch (SQLException | RuntimeException | Error failure) {
            try {
                connection.rollback();
                connection.setAutoCommit(true);
            } catch (SQLException | RuntimeException | Error cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
                runSuppressed(connection::close, failure);
            }
            throw failure;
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
