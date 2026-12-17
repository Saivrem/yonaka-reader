package org.dustyroom.be.utils;

import lombok.Getter;

import java.sql.SQLException;

/** Carries the SQLite result across the store boundary without losing the driver's error code. */
@Getter
public final class TransactionFailure extends SQLException {
    private final TransactionOutcome outcome;

    /** Report a rollback in the caller's terms. A later failure must not contradict the actual outcome. */
    public static String messageKey(SQLException error, String fallback) {
        if (!(error instanceof TransactionFailure failure)) {
            return fallback;
        }
        return switch (failure.getOutcome()) {
            case COMMITTED -> "database.committed";
            case UNKNOWN -> "database.unknown";
            case ROLLED_BACK -> fallback;
        };
    }

    public TransactionFailure(TransactionOutcome outcome, Exception cause) {
        super(cause.getMessage(), cause instanceof SQLException sql ? sql.getSQLState() : null,
                cause instanceof SQLException sql ? sql.getErrorCode() : 0, cause);
        this.outcome = outcome;
    }
}
